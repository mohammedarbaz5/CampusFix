"""Photo upload boundary and single-flight inference for the shared detector."""

import asyncio
import logging
from collections import Counter
from threading import Lock

from fastapi import APIRouter, File, HTTPException, UploadFile

from app.config import settings
from app.models.schemas import AnalysisResult
from app.services.mapper import CATEGORIES, CATEGORY_MAPPING
from app.services.yolo_detector import FORMATS, MAX_FILE_SIZE, InvalidPhoto, YOLODetector

router = APIRouter(prefix="/api/v1/vision", tags=["Computer Vision"])
logger = logging.getLogger("campusfix.vision")
_slot = Lock()
_counts = Counter(completed=0, rejected=0, failed=0, busy=0, timed_out=0)


def request_stats():
    return {**_counts, "in_flight": _slot.locked()}


def _finished(work):
    # A client timeout cannot cancel a running native inference call.
    _slot.release()
    if not work.cancelled():
        work.exception()  # Retrieve late exceptions even when the client has left.


@router.post("/analyze", response_model=AnalysisResult)
async def analyze_evidence_image(file: UploadFile = File(...)):
    """Analyze one still photograph. All suggestions require human review."""
    if file.content_type not in FORMATS:
        _counts["rejected"] += 1
        raise HTTPException(400, "Unsupported file format. Choose a JPG, PNG or WebP photo.")
    raw = await file.read(MAX_FILE_SIZE + 1)
    if len(raw) > MAX_FILE_SIZE:
        _counts["rejected"] += 1
        raise HTTPException(413, "The photo exceeds the 5 MB limit.")
    if not _slot.acquire(blocking=False):
        _counts["busy"] += 1
        raise HTTPException(503, "Photo analysis is busy. Try again shortly.", headers={"Retry-After": "2"})
    try:
        analyze = YOLODetector.get_instance().analyze_image
        work = asyncio.get_running_loop().run_in_executor(None, analyze, raw, file.content_type)
        work.add_done_callback(_finished)
    except Exception:
        _slot.release()
        raise HTTPException(503, "Photo analysis is unavailable.") from None
    try:
        result = await asyncio.wait_for(asyncio.shield(work), timeout=settings.INFERENCE_TIMEOUT)
        response = AnalysisResult.model_validate(result)
    except InvalidPhoto as exc:
        _counts["rejected"] += 1
        raise HTTPException(422, str(exc)) from None
    except asyncio.TimeoutError:
        _counts["timed_out"] += 1
        raise HTTPException(504, "Photo analysis timed out. Try again or continue manually.") from None
    except Exception as exc:
        _counts["failed"] += 1
        logger.warning("Photo analysis failed (%s)", type(exc).__name__)
        raise HTTPException(500, "Photo analysis failed. Try again or continue manually.") from None
    _counts["completed"] += 1
    return response


@router.get("/categories")
async def get_supported_categories():
    return {
        "mappings": CATEGORY_MAPPING,
        "campus_categories": CATEGORIES,
        "priority_levels": ["LOW", "MEDIUM", "HIGH", "CRITICAL"],
    }

