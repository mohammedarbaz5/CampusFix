"""Local photo analysis. Only a reviewed campus model can propose a default issue."""

import base64
import hashlib
import io
import logging
import math
import os
import time
from datetime import datetime, timezone
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageOps

from app.config import settings
from app.services.cv_analyzer import analyze_image_quality, detect_surface_cracks, detect_water_seepage
from app.services.mapper import DEFECTS, build_recommendation, suggestions

logger = logging.getLogger("campusfix.vision.detector")
ROOT = Path(__file__).resolve().parents[2]
VERSION = "2.0.0"
FORMATS = {"image/jpeg": "JPEG", "image/png": "PNG", "image/webp": "WEBP"}
MAX_FILE_SIZE = 5 * 1024 * 1024
PREVIEW_SIZE = 1280


class InvalidPhoto(ValueError):
    pass


def decode_photo(raw, content_type=None):
    if not raw or len(raw) > MAX_FILE_SIZE:
        raise InvalidPhoto("Select a photo up to 5 MB.")
    try:
        with Image.open(io.BytesIO(raw), formats=list(FORMATS.values())) as photo:
            if content_type and FORMATS.get(content_type) != photo.format:
                raise InvalidPhoto("The file type does not match the photo.")
            if (max(photo.size) > settings.MAX_SIDE or photo.width * photo.height > settings.MAX_PIXELS
                    or getattr(photo, "is_animated", False)):
                raise InvalidPhoto("Choose a smaller, still photo.")
            rgb = ImageOps.exif_transpose(photo).convert("RGB")
            return cv2.cvtColor(np.asarray(rgb), cv2.COLOR_RGB2BGR)
    except InvalidPhoto:
        raise
    except (OSError, SyntaxError, Image.DecompressionBombError, OverflowError, ValueError) as exc:
        raise InvalidPhoto("The photo is damaged or unsupported.") from exc


def select_device(requested):
    if requested == "cpu":
        return "cpu"
    try:
        import torch
        if torch.cuda.is_available():
            return "cuda"
    except (ImportError, OSError):
        logger.warning("PyTorch is unavailable.")
    if requested == "cuda":
        raise RuntimeError("CUDA was requested but is unavailable.")
    return "cpu"


def load_detector(path):
    # The service never needs to install packages or download weights.
    os.environ["YOLO_OFFLINE"] = "true"
    os.environ["YOLO_AUTOINSTALL"] = "false"
    from ultralytics import YOLO
    return YOLO(str(path))


class LocalModel:
    def __init__(self, filename, source, expected_digest=None):
        self.model = None
        self.source = source
        self.name = None
        self.version = None
        self.state = "disabled"
        if not filename:
            return
        path = ROOT / filename
        self.name = path.stem
        try:
            if path.suffix.lower() != ".pt" or not path.is_file():
                self.state = "missing"
                return
            with path.open("rb") as stream:
                digest = hashlib.file_digest(stream, "sha256").hexdigest()
            if source == "custom_yolo" and digest != (expected_digest or "").lower():
                self.state = "digest_mismatch"
                return
            model = load_detector(path)
            if model.task != "detect" or (
                source == "custom_yolo" and model.names != dict(enumerate(DEFECTS))
            ):
                self.state = "incompatible"
                return
            self.model = model
            self.version = digest
            self.state = "ready"
        except Exception as exc:
            self.state = "load_failed"
            logger.warning("%s load failed (%s)", source, type(exc).__name__)

    def info(self):
        return dict(model=self.name, version=self.version, available=self.model is not None, state=self.state)

    def detect(self, image, device, warnings):
        section = dict(model=self.name, version=self.version, available=self.model is not None,
                       detections=[], detected_count=0)
        custom = self.source == "custom_yolo"
        if self.model is None:
            warnings.append("Campus damage detection is unavailable." if custom
                            else "Object detection is unavailable.")
            return section
        threshold = settings.DEFECT_THRESHOLD if custom else settings.CONFIDENCE_THRESHOLD
        height, width = image.shape[:2]
        try:
            result = self.model.predict(source=image, device=device, conf=threshold, imgsz=640,
                                        iou=0.7, max_det=30, verbose=False)[0]
            detections = []
            for box in result.boxes:
                score = float(box.conf.item())
                cid = int(box.cls.item())
                coords = box.xyxy[0].tolist()
                if not threshold <= score <= 1 or not all(map(math.isfinite, coords)):
                    continue
                x1, y1, x2, y2 = map(round, coords)
                x1, y1 = max(0, x1), max(0, y1)
                x2, y2 = min(width, x2), min(height, y2)
                if x2 <= x1 or y2 <= y1 or cid not in self.model.names:
                    continue
                detections.append(dict(
                    class_id=cid, label=self.model.names[cid], source=self.source, confidence=score,
                    strength="strong" if score >= settings.STRONG_THRESHOLD else "uncertain",
                    box=dict(x1=x1, y1=y1, x2=x2, y2=y2),
                ))
            section.update(detections=detections, detected_count=len(detections))
        except Exception as exc:
            logger.warning("%s inference failed (%s)", self.source, type(exc).__name__)
            section["available"] = False
            warnings.append("Campus damage detection failed." if custom else "Object detection failed.")
        finally:
            # The cached Ultralytics predictor otherwise holds the previous photo and results.
            predictor = getattr(self.model, "predictor", None)
            if predictor is not None:
                predictor.batch = predictor.dataset = predictor.results = predictor.plotted_img = None
        return section


def preview_image(image):
    height, width = image.shape[:2]
    scale = min(1, PREVIEW_SIZE / max(height, width))
    if scale == 1:
        return image.copy()
    size = (max(1, round(width * scale)), max(1, round(height * scale)))
    return cv2.resize(image, size, interpolation=cv2.INTER_AREA)


def scale_box(box, from_shape, to_shape):
    sy, sx = to_shape[0] / from_shape[0], to_shape[1] / from_shape[1]
    return {key: round(value * (sx if key.startswith("x") else sy)) for key, value in box.items()}


def annotate(preview, shape, objects, indicators, defects, drafts):
    colors = {"general_yolo": (255, 200, 40), "opencv": (45, 180, 255), "custom_yolo": (125, 125, 255)}
    numbers = {(d["source"], d["detection_index"]): i for i, d in enumerate(drafts, 1)}
    for items in (objects, indicators, defects):
        for index, item in enumerate(items):
            source = item["source"]
            box = scale_box(item["box"], shape, preview.shape)
            color = colors[source]
            number = numbers.get((source, index))
            if number is None:
                continue
            name = item["label"].replace("_", " ")
            if source == "opencv":
                name = "line?" if item["label"] == "wall_crack" else "patch?"
            elif source == "custom_yolo":
                name += "?"
            label = f"#{number} {name}"
            x, y = box["x1"], box["y1"]
            cv2.rectangle(preview, (x, y), (box["x2"], box["y2"]), color, 2)
            width = cv2.getTextSize(label, cv2.FONT_HERSHEY_SIMPLEX, 0.5, 1)[0][0] + 8
            x, y = max(0, min(x, preview.shape[1] - width)), max(20, y)
            cv2.rectangle(preview, (x, y - 20), (x + width, y), color, -1)
            cv2.putText(preview, label, (x + 4, y - 5), cv2.FONT_HERSHEY_SIMPLEX,
                        0.5, (20, 20, 20), 1, cv2.LINE_AA)
    ok, buffer = cv2.imencode(".jpg", preview, [cv2.IMWRITE_JPEG_QUALITY, 85])
    return "data:image/jpeg;base64," + base64.b64encode(buffer).decode("ascii") if ok else None


class YOLODetector:
    _instance = None

    @classmethod
    def get_instance(cls):
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def __init__(self):
        self.device = select_device(settings.VISION_DEVICE)
        self.general = LocalModel(settings.YOLO_MODEL_NAME, "general_yolo")
        self.campus = LocalModel(settings.CAMPUS_WEIGHTS, "custom_yolo", settings.CAMPUS_SHA256)

    def is_loaded(self):
        return self.general.model is not None or self.campus.model is not None

    def get_device(self):
        return self.device

    def analyze_image(self, image_bytes, content_type=None):
        start = time.perf_counter()
        image = decode_photo(image_bytes, content_type)
        quality = analyze_image_quality(image)
        warnings = []
        objects = self.general.detect(image, self.device, warnings)
        defects = self.campus.detect(image, self.device, warnings)
        preview = preview_image(image)
        indicators = []
        if quality["quality_status"] != "POOR":
            indicators = detect_surface_cracks(preview, quality) + detect_water_seepage(preview, quality)
            for item in indicators:
                item["box"] = scale_box(item["box"], preview.shape, image.shape)
        context = objects["detections"]
        issues = defects["detections"]
        drafts = suggestions(context, indicators, quality, issues)
        rec = build_recommendation(context, indicators, quality, drafts)
        if quality["quality_status"] == "POOR":
            status = "POOR_QUALITY"
        elif rec["selection"] is not None:
            status = "REVIEW"
        elif issues or indicators:
            status = "UNCERTAIN"
        else:
            status = "UNKNOWN"

        items = context + issues + indicators
        annotated = None
        if drafts:
            annotated = annotate(preview, image.shape, context, indicators, issues, drafts)
        return dict(
            success=True, status=status, analyzed_at=datetime.now(timezone.utc), version=VERSION,
            device=self.device, image_quality=quality, object_detection=objects, defect_detection=defects,
            damage_analysis=dict(method="OPENCV_HEURISTICS", status="PRELIMINARY", indicators=indicators),
            suggestions=drafts, recommendation=rec, warnings=warnings, annotated_image=annotated,
            processing_time_ms=round((time.perf_counter() - start) * 1000, 1),
            suggested_category=rec["suggested_category"], suggested_priority=rec["suggested_priority"],
            damage_severity=rec["damage_severity"], confidence=rec["confidence"], summary=rec["reasoning"],
            detected_items=[dict(label=item["label"], source=item["source"], box=item["box"],
                                 confidence=item.get("confidence")) for item in items],
        )
