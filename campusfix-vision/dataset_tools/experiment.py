"""Offline readiness, controlled transfer learning and independent holdout evaluation."""
import argparse
import csv
import hashlib
import json
import os
import platform
import re
import time
from collections import Counter, defaultdict
from importlib.metadata import distributions
from pathlib import Path

import yaml

from app.services.mapper import DEFECTS
from dataset_tools.validator import DatasetValidator, VALID_IMAGE_EXTS

ROOT = Path(__file__).resolve().parents[1]
CONFIG = ROOT / "configs/train_config.yaml"
SPLITS = ("train", "val", "test")


def audit(root):
    for split in SPLITS:
        for kind in ("images", "labels"):
            (root / kind / split).mkdir(parents=True, exist_ok=True)
    validator = DatasetValidator(root)
    report = validator.validate()
    errors = [f"{i.filename} {i.issue_type}" for i in report.issues]
    spec = yaml.safe_load(validator.yaml_path.read_text())
    if validator.names != dict(enumerate(DEFECTS)) or validator.nc != len(DEFECTS):
        errors.append("Class IDs must match the deployed defect taxonomy.")
    if any(spec.get(s) != "images/" + s for s in SPLITS):
        errors.append("Unexpected split path")
    manifest = root / "review.csv"
    records = {}
    if manifest.exists():
        with manifest.open(encoding="utf-8-sig", newline="") as stream:
            reader = csv.DictReader(stream)
            required = {"filename", "group", "source", "authorized", "reviewed"}
            if not required.issubset(reader.fieldnames or []):
                errors.append("Missing required review.csv columns.")
            for row in reader:
                name = row.get("filename")
                if not name or None in row:
                    errors.append(f"Invalid review.csv row {reader.line_num}")
                    continue
                if name in records:
                    errors.append("Repeated manifest entry " + name)
                records[name] = row
    else:
        errors.append("Missing review.csv with group, source, authorization and human review.")
    groups = {}
    digest = hashlib.sha256()
    digest.update(validator.yaml_path.read_bytes())
    if manifest.exists():
        digest.update(manifest.read_bytes())
    positives = Counter()
    images = set()
    for split in SPLITS:
        covered = Counter()
        for image in sorted((root / "images" / split).iterdir()):
            if image.suffix.lower() not in VALID_IMAGE_EXTS or image.name.startswith(".") or not image.is_file():
                errors.append("Unexpected training input " + image.name)
                continue
            record = records.get(image.name, {})
            images.add(image.name)
            group = (record.get("group") or "").strip().casefold()
            if not group or not (record.get("source") or "").strip() or any(
                record.get(k) != "yes" for k in ("authorized", "reviewed")
            ):
                errors.append("Missing approval or provenance for " + image.name)
            if group and groups.setdefault(group, split) != split:
                errors.append("Group spans splits " + group)
            label = root / "labels" / split / (image.stem + ".txt")
            if label.exists() and report.is_valid:
                classes = {int(line.split()[0]) for line in label.read_text().splitlines() if line.strip()}
                positives.update(classes)
                covered.update(classes)
                digest.update((split + "/" + image.name + validator.compute_sha256(image)
                               + validator.compute_sha256(label)).encode())
        if len(covered) != validator.nc or not report.split_summary[split]["empty_labels"]:
            errors.append(f"{split} needs every class and reviewed negative photographs.")
    for name in sorted(records.keys() - images):
        errors.append("Manifest entry has no matching image " + name)
    return {"splits": report.split_summary, "boxes": report.class_distribution,
            "positive_images": {k: positives[i] for i, k in validator.names.items()},
            "duplicates": report.duplicate_images, "corrupt": report.corrupted_images,
            "missing": report.missing_labels, "orphaned": report.orphaned_labels,
            "errors": errors, "dataset_version": None if errors else digest.hexdigest()}


def overlap(a, b):
    x = max(0, min(a[2], b[2]) - max(a[0], b[0]))
    y = max(0, min(a[3], b[3]) - max(a[1], b[1]))
    union = (a[2]-a[0])*(a[3]-a[1]) + (b[2]-b[0])*(b[3]-b[1]) - x*y
    return x*y / union if union else 0


def scores(tp, fp, fn):
    return dict(tp=tp, fp=fp, fn=fn, precision=tp/max(1, tp+fp), recall=tp/max(1, tp+fn),
                f1=2*tp/max(1, 2*tp+fp+fn))


def evaluate(model, data, split, directory, threshold, device, size):
    # Keep the low confidence sweep for AP separate from operating-point matching.
    metrics = model.val(data=str(data), split=split, imgsz=size, device=device, workers=0,
                        batch=1, conf=0.001, iou=0.7, plots=True, project=str(directory), name="curves")
    counts = [[0, 0, 0] for _ in DEFECTS]
    negatives = false_alarms = 0
    root = Path(yaml.safe_load(data.read_text())["path"])
    by_scene = defaultdict(lambda: [0, 0, 0])
    with (root / "review.csv").open(encoding="utf-8-sig", newline="") as f:
        scenes = {r["filename"]: r.get("scenario") or "unspecified" for r in csv.DictReader(f)}
    for image in sorted((root / "images" / split).iterdir()):
        truth = []
        for line in (root / "labels" / split / (image.stem + ".txt")).read_text().splitlines():
            if line.strip():
                c, x, y, w, h = map(float, line.split())
                truth.append((int(c), (x-w/2, y-h/2, x+w/2, y+h/2)))
        result = model.predict(str(image), imgsz=size, conf=threshold, device=device, iou=0.7,
                               max_det=30, verbose=False)[0]
        if not truth:
            negatives += 1
            false_alarms += int(len(result.boxes) > 0)
        scene = by_scene[scenes[image.name]]
        for box in sorted(result.boxes, key=lambda b: float(b.conf.item()), reverse=True):
            cid = int(box.cls.item())
            coords = box.xyxyn[0].tolist()
            iou, index = max(((overlap(coords, target), i) for i, (k, target) in enumerate(truth)
                              if k == cid), default=(0, -1))
            kind = 0 if iou >= 0.5 else 1
            counts[cid][kind] += 1
            scene[kind] += 1
            if kind == 0:
                truth.pop(index)
        for cid, _ in truth:
            counts[cid][2] += 1
            scene[2] += 1
    return dict(split=split, threshold=threshold, match_iou=0.5, map50=metrics.box.map50,
                map50_95=metrics.box.map, ms_per_image=metrics.speed, negative_images=negatives,
                negative_false_alarms=false_alarms, micro=scores(*map(sum, zip(*counts))),
                classes={name: scores(*counts[i]) for i, name in enumerate(DEFECTS)},
                scenarios={name: scores(*c) for name, c in by_scene.items()})


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["audit", "train", "val", "test"])
    parser.add_argument("--run", help="New training version or existing run to evaluate")
    parser.add_argument("--threshold", type=float, default=0.40)
    parser.add_argument("--device", choices=["cpu", "cuda", "auto"], default="auto")
    args = parser.parse_args()
    cfg = yaml.safe_load(CONFIG.read_text())
    spec = ROOT / cfg.pop("data")
    audit_result = audit(spec.parent)
    print(json.dumps(audit_result, indent=2))
    if args.action == "audit":
        return
    if audit_result["errors"]:
        parser.error("Training and evaluation blocked by dataset audit.")
    if not re.fullmatch("[A-Za-z0-9_-]{1,64}", args.run or "") or not 0 < args.threshold < 1:
        parser.error("Supply a run ID and a threshold between zero and one.")
    from app.services.yolo_detector import select_device
    os.environ["YOLO_OFFLINE"] = "true"
    os.environ["YOLO_AUTOINSTALL"] = "false"
    import torch
    from ultralytics import YOLO

    device = select_device(args.device)
    project = ROOT / cfg.pop("project")
    run = project / args.run
    training = args.action == "train"
    base = ROOT / cfg.pop("model")
    weights = base if training else run / "weights/best.pt"
    if not weights.is_file():
        parser.error("Required local checkpoint missing")
    output = run if training else run / f"{args.action}-{time.time_ns()}"
    if not training:
        previous = json.loads((run / "experiment.json").read_text())
        if previous["dataset_version"] != audit_result["dataset_version"]:
            parser.error("Dataset changed since training.")
        cfg = previous["config"]
    if output.exists():
        parser.error("This run already exists. Choose a new run ID.")
    output.mkdir(exist_ok=False, parents=True)
    data = output / "data.yaml"
    data.write_text(yaml.safe_dump(dict(path=str(spec.parent), nc=len(DEFECTS),
                                        names=list(DEFECTS), **{s: f"images/{s}" for s in SPLITS})))
    metadata = dict(run=args.run, dataset_version=audit_result["dataset_version"], config=cfg,
                    checkpoint=weights.name, sha256=DatasetValidator.compute_sha256(weights),
                    python=platform.python_version(), hardware=platform.processor(), device=device,
                    gpu=torch.cuda.get_device_name() if device == "cuda" else None,
                    dependencies={d.name: d.version for d in distributions()})
    log = output / "experiment.json"
    log.write_text(json.dumps(metadata, indent=2))
    start = time.perf_counter()
    model = YOLO(str(weights))
    if training:
        model.train(data=str(data), project=str(project), name=args.run, exist_ok=True, device=device, **cfg)
    else:
        if model.names != dict(enumerate(DEFECTS)):
            parser.error("Incompatible checkpoint")
        metadata["metrics"] = evaluate(model, data, args.action, output, args.threshold, device, cfg["imgsz"])
    metadata["seconds"] = time.perf_counter() - start
    log.write_text(json.dumps(metadata, indent=2, default=float))


if __name__ == "__main__":
    main()
