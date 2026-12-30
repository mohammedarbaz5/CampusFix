"""Temporary test inputs exercise review gates and metrics without training a model."""
import shutil
from types import SimpleNamespace

import cv2
import numpy as np
import yaml

from dataset_tools.experiment import ROOT, SPLITS, audit, evaluate


def fixture(root):
    shutil.copyfile(ROOT / "datasets/campus_damage/data.yaml", root / "data.yaml")
    rows = ["filename,group,source,authorized,reviewed,scenario"]
    for index, split in enumerate(SPLITS):
        for kind in ("images", "labels"):
            (root / kind / split).mkdir(parents=True)
        for n in range(6):
            stem = f"{split}_{n}"
            image = np.full((48, 48, 3), 10 * index + n, dtype=np.uint8)
            assert cv2.imwrite(str(root / "images" / split / f"{stem}.png"), image)
            label = "" if n == 5 else f"{n} 0.5 0.5 0.2 0.2\n"
            (root / "labels" / split / f"{stem}.txt").write_text(label)
            rows.append(f"{stem}.png,group-{index},test-fixture,yes,yes,example")
    manifest = root / "review.csv"
    manifest.write_text("\n".join(rows))
    return manifest


def test_review_required_and_split_leakage_blocked(tmp_path):
    manifest = fixture(tmp_path)
    valid = audit(tmp_path)
    assert valid["errors"] == []
    assert len(valid["dataset_version"]) == 64
    assert set(valid["positive_images"].values()) == {3}
    rows = manifest.read_text()
    for invalid in [
        rows.replace("group-1", "GROUP-0"), rows.replace("yes,yes", "yes,no", 1),
        rows.replace("yes,yes", "no,yes", 1), rows.replace("filename", "file"),
        rows + "\nextra.jpg,unknown,fixture,yes,yes,example", rows + "\n" + rows.splitlines()[1],
    ]:
        manifest.write_text(invalid)
        assert audit(tmp_path)["dataset_version"] is None
    manifest.write_text(rows)
    (tmp_path / "labels/test/test_0.txt").write_text("0 0.5 0.5 0.3 0.2")
    assert audit(tmp_path)["dataset_version"] != valid["dataset_version"]
    assert audit(tmp_path)["errors"] == []
    (tmp_path / "labels/train/train_5.txt").write_text("0 0.5 0.5 0.3 0.2")
    assert audit(tmp_path)["dataset_version"] is None


def test_metrics_match_each_box_once_and_count_negative_false_alarms(tmp_path):
    fixture(tmp_path)
    data = tmp_path / "resolved.yaml"
    data.write_text(yaml.safe_dump({"path": str(tmp_path)}))
    box = SimpleNamespace(conf=np.array(.8), cls=np.array(0), xyxyn=np.array([[.4, .4, .6, .6]]))
    metrics = SimpleNamespace(box=SimpleNamespace(map50=.3, map=.2), speed={})

    def predict(path, **kwargs):
        assert kwargs["conf"] == .4
        guesses = [box, box] if path.endswith("test_0.png") else [box] if path.endswith("test_5.png") else []
        return [SimpleNamespace(boxes=guesses)]

    model = SimpleNamespace(val=lambda **kwargs: metrics, predict=predict)
    result = evaluate(model, data, "test", tmp_path, .4, "cpu", 640)
    assert result["negative_images"] == result["negative_false_alarms"] == 1
    assert result["micro"]["tp"] == 1
    assert result["micro"]["fp"] == 2
    assert result["micro"]["fn"] == 4
    assert result["micro"] == result["scenarios"]["example"]
