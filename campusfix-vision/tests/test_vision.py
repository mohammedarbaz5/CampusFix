"""
test_vision.py - Comprehensive Unit & Validation Tests for CampusFix+ Computer Vision.

Covers:
1. Normal campus images
2. Wall crack candidate images
3. Water seepage candidate images
4. Furniture images (YOLO localized)
5. Blurry images (blur detected)
6. Dark / underexposed images
7. Invalid files (rejection validation)
8. Response structure schema compliance (Phase 4)
"""

import hashlib
import io
import time
from threading import Event
from types import SimpleNamespace

from PIL import Image
import cv2
import numpy as np
import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.config import settings
from app.services.mapper import DEFECTS, build_recommendation
from app.services.yolo_detector import LocalModel, MAX_FILE_SIZE, YOLODetector
from app.services.cv_analyzer import analyze_image_quality, detect_surface_cracks, detect_water_seepage

@pytest.fixture
def client():
    with TestClient(app) as test_client:
        yield test_client

def encode_jpeg(img_np: np.ndarray) -> bytes:
    _, buf = cv2.imencode(".jpg", img_np)
    return buf.tobytes()

@pytest.fixture
def normal_image_bytes():
    """Generates a clean, well-lit normal synthetic image."""
    img = np.full((400, 400, 3), 190, dtype=np.uint8)
    cv2.rectangle(img, (50, 50), (200, 200), (120, 120, 120), -1)
    return encode_jpeg(img)

@pytest.fixture
def blurry_image_bytes():
    """Generates an intentionally blurred image (low Laplacian variance)."""
    img = np.full((300, 300, 3), 160, dtype=np.uint8)
    cv2.circle(img, (150, 150), 60, (100, 100, 100), -1)
    # Heavy Gaussian blur to reduce high-frequency edges
    blurred = cv2.GaussianBlur(img, (45, 45), 0)
    return encode_jpeg(blurred)

@pytest.fixture
def dark_image_bytes():
    """Generates an underexposed / dark image."""
    img = np.full((300, 300, 3), 20, dtype=np.uint8)
    return encode_jpeg(img)

@pytest.fixture
def crack_image_bytes():
    """Generates a synthetic high-contrast jagged fissure on a light background."""
    img = np.full((500, 500, 3), 220, dtype=np.uint8)
    # Draw a jagged, irregular non-straight line (natural crack signature)
    points = np.array([
        [100, 60], [120, 110], [115, 160], [140, 210],
        [135, 270], [170, 330], [165, 400], [190, 450]
    ], np.int32)
    cv2.polylines(img, [points], isClosed=False, color=(15, 15, 15), thickness=3)
    return encode_jpeg(img)

@pytest.fixture
def seepage_image_bytes():
    """Generates an image with a diffuse, localized discoloration patch."""
    img = np.full((400, 400, 3), (200, 200, 200), dtype=np.uint8)
    # Draw saturated moisture patch with diffuse gradient
    for r in range(60, 10, -5):
        alpha = (65 - r) / 60.0
        color = (int(80 * alpha + 200 * (1 - alpha)), int(110 * alpha + 200 * (1 - alpha)), int(70 * alpha + 200 * (1 - alpha)))
        cv2.circle(img, (200, 200), r, color, -1)
    return encode_jpeg(img)

# --- 1. Basic Endpoint Tests ---

def test_root_endpoint(client):
    response = client.get("/")
    assert response.status_code == 200
    data = response.json()
    assert data["status"] == "online"
    assert "version" in data

def test_health_check_endpoint(client):
    response = client.get("/health")
    assert response.status_code == 200
    data = response.json()
    assert data["status"] == ("healthy" if data["model_loaded"] else "degraded")
    assert data["service"] == "campusfix-vision"
    assert data["model_loaded"] == any(m["available"] for m in data["models"].values())
    assert set(data["models"]) == {"general_yolo", "custom_yolo"}
    assert data["requests"]["in_flight"] is False
    assert "device" in data

def test_categories_endpoint(client):
    response = client.get("/api/v1/vision/categories")
    assert response.status_code == 200
    data = response.json()
    assert "mappings" in data
    assert "campus_categories" in data
    assert "CIVIL" in data["campus_categories"]
    assert "ELECTRICAL" in data["campus_categories"]

# --- 2. Phase 1 & 4: Response Structure & Normal Analysis ---

def test_analyze_normal_image_schema(client, normal_image_bytes):
    response = client.post(
        "/api/v1/vision/analyze",
        files={"file": ("campus_normal.jpg", normal_image_bytes, "image/jpeg")}
    )
    assert response.status_code == 200
    data = response.json()

    # Verify structured sections exist
    assert data["success"] is True
    assert "image_quality" in data
    assert "object_detection" in data
    assert "damage_analysis" in data
    assert "recommendation" in data
    assert "annotated_image" in data
    assert "defect_detection" in data
    assert data["analyzed_at"] and data["version"]
    assert data["recommendation"]["damage_severity"] == "UNASSESSED"

    # Verify Image Quality section
    iq = data["image_quality"]
    assert "blur_detected" in iq
    assert "brightness" in iq
    assert "contrast" in iq
    assert "quality_status" in iq
    assert iq["resolution"]["width"] == 400
    assert iq["resolution"]["height"] == 400

    # Verify Object Detection section
    od = data["object_detection"]
    assert "model" in od
    assert "detected_count" in od
    assert isinstance(od["detections"], list)

    # Verify Damage Analysis section
    da = data["damage_analysis"]
    assert da["method"] == "OPENCV_HEURISTICS"
    assert da["status"] == "PRELIMINARY"
    assert isinstance(da["indicators"], list)

    # Verify Recommendation section
    rec = data["recommendation"]
    assert rec["requires_human_review"] is True
    assert rec["suggested_priority"] in ["LOW", "MEDIUM", "HIGH"]
    assert "reasoning" in rec

    # Verify legacy backward-compatibility fields
    assert "suggested_category" in data
    assert "suggested_priority" in data
    assert "damage_severity" in data

# --- 3. Phase 2: Image Quality Analysis Tests ---

def test_blurry_image_analysis(client, blurry_image_bytes):
    response = client.post(
        "/api/v1/vision/analyze",
        files={"file": ("blurry_sample.jpg", blurry_image_bytes, "image/jpeg")}
    )
    assert response.status_code == 200
    data = response.json()
    iq = data["image_quality"]
    assert iq["blur_detected"] is True
    assert iq["blur_score"] < 75.0
    assert data["status"] == "POOR_QUALITY"
    assert data["suggestions"] == []

def test_dark_image_analysis(client, dark_image_bytes):
    response = client.post(
        "/api/v1/vision/analyze",
        files={"file": ("dark_sample.jpg", dark_image_bytes, "image/jpeg")}
    )
    assert response.status_code == 200
    data = response.json()
    iq = data["image_quality"]
    assert iq["brightness_status"] == "UNDEREXPOSED"
    assert iq["brightness"] < 0.22
    assert data["status"] == "POOR_QUALITY"
    assert data["suggestions"] == []
    assert data["confidence"] is None
    assert data["recommendation"]["selection"] is None

# --- 4. Phase 3: Damage Analysis Heuristics Tests ---

def test_crack_candidate_detection(crack_image_bytes):
    img_arr = np.frombuffer(crack_image_bytes, np.uint8)
    img = cv2.imdecode(img_arr, cv2.IMREAD_COLOR)
    quality = analyze_image_quality(img)

    cracks = detect_surface_cracks(img, quality)
    # Should identify the jagged fissure
    assert len(cracks) >= 1
    assert cracks[0]["indicator_type"] == "SURFACE_CRACK_CANDIDATE"
    assert cracks[0]["reliability"] == "PRELIMINARY_HEURISTIC"
    assert "confidence" not in cracks[0]

def test_dark_image_suppresses_false_seepage(dark_image_bytes):
    img_arr = np.frombuffer(dark_image_bytes, np.uint8)
    img = cv2.imdecode(img_arr, cv2.IMREAD_COLOR)
    quality = analyze_image_quality(img)

    # In a dark image, dark shadows must NOT be classified as seepage
    seepage = detect_water_seepage(img, quality)
    assert len(seepage) == 0


def test_discoloration_is_an_unscored_pattern():
    photo = np.full((400, 400, 3), 185, dtype=np.uint8)
    cv2.circle(photo, (170, 210), 68, (45, 65, 90), -1)
    indicators = detect_water_seepage(photo, analyze_image_quality(photo))
    assert len(indicators) == 1
    assert indicators[0]["indicator_type"] == "MOISTURE_STAIN_CANDIDATE"
    assert "confidence" not in indicators[0]

def test_recommendation_never_assigns_critical_from_image_alone():
    damage_indicators = [{
        "label": "wall_crack",
        "confidence": 0.72,
        "indicator_type": "SURFACE_CRACK_CANDIDATE"
    }]
    quality = {"quality_status": "ACCEPTABLE"}
    rec = build_recommendation([], damage_indicators, quality)

    # Heuristic alone must never assign CRITICAL priority
    assert rec["suggested_priority"] != "CRITICAL"
    assert rec["requires_human_review"] is True

# --- 5. File Validation & Error Handling ---

def test_reject_non_image_file(client):
    response = client.post(
        "/api/v1/vision/analyze",
        files={"file": ("document.pdf", b"%PDF-1.4 dummy", "application/pdf")}
    )
    assert response.status_code == 400
    assert "Unsupported file format" in response.json()["detail"]

def test_reject_corrupted_image(client):
    response = client.post(
        "/api/v1/vision/analyze",
        files={"file": ("corrupt.jpg", b"not-a-valid-image-byte-sequence", "image/jpeg")}
    )
    assert response.status_code == 422
    assert "unsupported" in response.json()["detail"]


# --- 6. Regression Tests ---

def test_analyze_structured_image_no_numpy_unpack_error(client):
    """Regression: images with straight edges must not crash HoughLinesP unpacking (OpenCV 5.x)."""
    img = np.ones((640, 640, 3), dtype=np.uint8) * 180
    # Furniture-like rectangles that produce strong edges -> HoughLinesP lines
    cv2.rectangle(img, (100, 200), (350, 450), (120, 80, 50), -1)
    cv2.rectangle(img, (100, 200), (350, 450), (80, 50, 30), 3)
    cv2.rectangle(img, (400, 100), (580, 500), (100, 100, 100), -1)
    cv2.rectangle(img, (400, 100), (580, 500), (60, 60, 60), 3)
    # Add noise for realism
    noise = np.random.randint(-20, 20, img.shape, dtype=np.int16)
    img = np.clip(img.astype(np.int16) + noise, 0, 255).astype(np.uint8)

    response = client.post(
        "/api/v1/vision/analyze",
        files={"file": ("structured.jpg", encode_jpeg(img), "image/jpeg")}
    )
    assert response.status_code == 200
    data = response.json()
    assert data["success"] is True
    assert "image_quality" in data
    assert "object_detection" in data
    assert "damage_analysis" in data


def post_photo(client, raw, mime="image/jpeg"):
    return client.post("/api/v1/vision/analyze", files={"file": ("photo", raw, mime)})


def test_upload_boundaries(client, monkeypatch, normal_image_bytes):
    assert post_photo(client, normal_image_bytes, "image/png").status_code == 422
    assert post_photo(client, b"").status_code == 422
    assert post_photo(client, b"0" * (MAX_FILE_SIZE + 1)).status_code == 413
    monkeypatch.setattr(settings, "MAX_SIDE", 399)
    assert post_photo(client, normal_image_bytes).status_code == 422
    monkeypatch.setattr(settings, "MAX_SIDE", 400)
    monkeypatch.setattr(settings, "MAX_PIXELS", 159999)
    assert post_photo(client, normal_image_bytes).status_code == 422


def test_exif_orientation_and_animation(client):
    raw = io.BytesIO()
    image = Image.new("RGB", (640, 400), "white")
    exif = Image.Exif()
    exif[274] = 6
    image.save(raw, "JPEG", exif=exif)
    result = post_photo(client, raw.getvalue()).json()
    assert result["image_quality"]["resolution"]["width"] == 400
    raw = io.BytesIO()
    image.save(raw, "PNG", save_all=True, append_images=[Image.new("RGB", image.size, "black")])
    assert post_photo(client, raw.getvalue(), "image/png").status_code == 422


def test_disabled_models_still_analyze_quality(client, monkeypatch, crack_image_bytes):
    detector = YOLODetector.get_instance()
    monkeypatch.setattr(detector, "general", LocalModel(None, "general_yolo"))
    monkeypatch.setattr(detector, "campus", LocalModel(None, "custom_yolo"))
    assert client.get("/health").json()["status"] == "degraded"
    result = post_photo(client, crack_image_bytes).json()
    assert result["status"] == "UNCERTAIN"
    assert result["suggestions"][0]["source"] == "opencv"
    assert result["suggestions"][0]["confidence"] is None
    assert result["recommendation"]["suggested_title"] is None
    assert result["annotated_image"].startswith("data:image/jpeg;base64,")
    assert result["warnings"]


def test_checkpoint_requires_digest_and_exact_class_ids(monkeypatch, tmp_path):
    path = tmp_path / "test.pt"
    path.write_bytes(b"test fixture")
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    calls = []
    model = SimpleNamespace(names={0: "chair"}, task="detect")

    def loader(filename):
        calls.append(filename)
        return model

    monkeypatch.setattr("app.services.yolo_detector.load_detector", loader)
    assert LocalModel(path, "custom_yolo").state == "digest_mismatch"
    assert LocalModel(path, "custom_yolo", "0" * 64).state == "digest_mismatch"
    assert not calls
    assert LocalModel(path, "custom_yolo", digest).state == "incompatible"
    model.names = dict(enumerate(DEFECTS))
    assert LocalModel(path, "custom_yolo", digest).version == digest


def fake_model(names, *boxes):
    predictions = [SimpleNamespace(cls=np.array(i), conf=np.array(score), xyxy=np.array([coords]))
                   for i, score, coords in boxes]
    return SimpleNamespace(names=names, predict=lambda **kw: [SimpleNamespace(boxes=predictions)])


def test_context_is_not_damage(client, monkeypatch, normal_image_bytes):
    detector = YOLODetector.get_instance()
    monkeypatch.setattr(detector.general, "model", fake_model({0: "chair"}, (0, .97, [-10, 20, 999, 370])))
    monkeypatch.setattr(detector.campus, "model", None)
    result = post_photo(client, normal_image_bytes).json()
    assert result["status"] == "UNKNOWN"
    assert result["confidence"] is None
    assert result["recommendation"]["selection"] is None
    assert result["suggestions"][0]["title"] == "Chair inspection request"
    assert result["object_detection"]["detections"][0]["box"] == dict(x1=0, y1=20, x2=400, y2=370)


@pytest.mark.parametrize("scores, status, selected", [
    ([.39], "UNKNOWN", None), ([.42], "UNCERTAIN", None), ([.70], "REVIEW", 0),
    ([.81, .88], "UNCERTAIN", None),
])
def test_defect_selection(client, monkeypatch, normal_image_bytes, scores, status, selected):
    detector = YOLODetector.get_instance()
    monkeypatch.setattr(detector.general, "model", None)
    boxes = [(2, score, [10 + 200*i, 5, 80 + 200*i, 90]) for i, score in enumerate(scores)]
    monkeypatch.setattr(detector.campus, "model", fake_model(dict(enumerate(DEFECTS)), *boxes))
    result = post_photo(client, normal_image_bytes).json()
    assert result["status"] == status
    assert result["recommendation"]["selection"] == selected
    assert result["suggested_priority"] == ("MEDIUM" if selected is None else "HIGH")
    assert result["confidence"] == (None if selected is None else scores[selected])
    if len(scores) > 1:
        assert [s["region"] for s in result["suggestions"]] == ["upper left", "upper center"]


def test_inference_failure_is_isolated(client, monkeypatch, normal_image_bytes):
    def fail(**kwargs):
        raise RuntimeError("sensitive path")

    detector = YOLODetector.get_instance()
    monkeypatch.setattr(detector.campus, "model", SimpleNamespace(predict=fail))
    response = post_photo(client, normal_image_bytes)
    assert response.status_code == 200
    assert "sensitive path" not in response.text
    assert not response.json()["defect_detection"]["available"]
    assert response.json()["warnings"]


def test_timeout_retains_slot_until_worker_finishes(client, monkeypatch, normal_image_bytes):
    gate = Event()

    def blocked(*args):
        gate.wait(5)
        return {}

    monkeypatch.setattr(YOLODetector.get_instance(), "analyze_image", blocked)
    monkeypatch.setattr(settings, "INFERENCE_TIMEOUT", 0.05)
    try:
        assert post_photo(client, normal_image_bytes).status_code == 504
        assert client.get("/health").json()["requests"]["in_flight"]
        assert post_photo(client, normal_image_bytes).status_code == 503
    finally:
        gate.set()
    for _ in range(50):
        if not client.get("/health").json()["requests"]["in_flight"]:
            break
        time.sleep(.01)
    assert not client.get("/health").json()["requests"]["in_flight"]
