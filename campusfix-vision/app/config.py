from typing import Literal

from pydantic import Field, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    HOST: str = "127.0.0.1"
    PORT: int = 8000
    DEBUG: bool = False
    YOLO_MODEL_NAME: str = "yolov8n.pt"
    # Only point at an independently evaluated, trusted local checkpoint.
    CAMPUS_WEIGHTS: str | None = None
    CAMPUS_SHA256: str | None = None
    VISION_DEVICE: Literal["auto", "cpu", "cuda"] = "auto"
    CONFIDENCE_THRESHOLD: float = Field(0.25, gt=0, lt=1)
    DEFECT_THRESHOLD: float = Field(0.40, gt=0, lt=1)
    STRONG_THRESHOLD: float = Field(0.70, gt=0, le=1)
    BLUR_THRESHOLD: float = Field(75, gt=0)
    DARK_THRESHOLD: float = Field(0.22, gt=0, lt=1)
    BRIGHT_THRESHOLD: float = Field(0.85, gt=0, lt=1)
    MIN_CONTRAST: float = Field(0.2, gt=0, lt=1)
    MIN_SIDE: int = Field(300, gt=0)
    MAX_PIXELS: int = Field(16_000_000, gt=0, le=24_000_000)
    MAX_SIDE: int = Field(8192, gt=0, le=16384)
    INFERENCE_TIMEOUT: float = Field(22, gt=0)
    ALLOWED_ORIGINS: list[str] = ["http://localhost:5173", "http://127.0.0.1:5173"]

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    @model_validator(mode="after")
    def thresholds(self):
        if self.DARK_THRESHOLD >= self.BRIGHT_THRESHOLD or self.STRONG_THRESHOLD < self.DEFECT_THRESHOLD:
            raise ValueError("Invalid vision threshold ordering")
        return self


settings = Settings()
