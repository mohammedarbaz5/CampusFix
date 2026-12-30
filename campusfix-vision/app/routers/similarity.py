"""Local, bounded similarity primitives. No database, URLs or client-supplied paths."""
import base64
import hashlib
import io
import os
from collections import OrderedDict
from functools import lru_cache
from threading import Lock
from typing import Annotated

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel, ConfigDict, Field
from PIL import Image, ImageOps

router = APIRouter(prefix="/api/v1/similarity", tags=["Similarity"])
MODEL = "sentence-transformers/all-MiniLM-L6-v2"
Text = Annotated[str, Field(min_length=1, max_length=900)]
_lock = Lock()
_vectors = OrderedDict()


class Batch(BaseModel):
    model_config = ConfigDict(extra="forbid")
    query: Text
    candidates: list[Text] = Field(min_length=1, max_length=32)


class Photo(BaseModel):
    model_config = ConfigDict(extra="forbid")
    image: str = Field(min_length=16, max_length=6990508)


@lru_cache(maxsize=1)
def encoder():
    if os.getenv("CAMPUSFIX_SEMANTIC") != "1":
        return None
    try:
        from sentence_transformers import SentenceTransformer
        return SentenceTransformer(MODEL, device="cpu", local_files_only=True, trust_remote_code=False)
    except Exception:
        return None


@router.post("/batch")
def batch(payload: Batch):
    with _lock:
        model = encoder()
        if model is None:
            raise HTTPException(503, "Local semantic model unavailable")
        texts = [payload.query, *payload.candidates]
        keys = [hashlib.sha256(t.encode()).digest() for t in texts]
        missing = {key: text for key, text in zip(keys, texts) if key not in _vectors}
        if missing:
            try:
                values = model.encode(list(missing.values()), normalize_embeddings=True,
                                      batch_size=8, show_progress_bar=False)
            except Exception:
                raise HTTPException(503, "Embedding calculation failed") from None
            _vectors.update(zip(missing, values))
        vectors = [_vectors[k] for k in keys]
        for key in keys:
            _vectors.move_to_end(key)
        while len(_vectors) > 512:
            _vectors.popitem(last=False)
        return {"model": MODEL, "scores": [max(-1., min(1., float(vectors[0] @ v))) for v in vectors[1:]]}


@router.post("/image")
def fingerprint(payload: Photo):
    try:
        raw = base64.b64decode(payload.image, validate=True)
        if len(raw) > 5 * 1024 * 1024:
            raise ValueError()
        with Image.open(io.BytesIO(raw), formats=["JPEG", "PNG", "WEBP"]) as image:
            if image.width * image.height > 16_000_000 or getattr(image, "is_animated", False):
                raise ValueError()
            thumb = ImageOps.exif_transpose(image).convert("L").resize((9, 8), Image.Resampling.LANCZOS)
            pixels = thumb.tobytes()
            if max(pixels) - min(pixels) < 12:
                return {"hash": None}
            bits = 0
            for i in range(72):
                if i % 9 != 8:
                    bits = (bits << 1) | int(pixels[i] > pixels[i + 1])
            return {"hash": f"{bits:016x}"}
    except (ValueError, OSError, SyntaxError, Image.DecompressionBombError):
        raise HTTPException(422, "Unsupported or oversized photograph") from None
