from datetime import datetime
from typing import Literal

from pydantic import BaseModel, Field, model_validator

Source = Literal["general_yolo", "custom_yolo", "opencv"]
Strength = Literal["strong", "uncertain"]


class BoundingBox(BaseModel):
    x1: int = Field(ge=0)
    y1: int = Field(ge=0)
    x2: int
    y2: int

    @model_validator(mode="after")
    def area(self):
        if self.x2 <= self.x1 or self.y2 <= self.y1:
            raise ValueError("Invalid detection bounds")
        return self


class ResolutionInfo(BaseModel):
    width: int
    height: int
    megapixels: float


class ImageQualitySection(BaseModel):
    blur_detected: bool
    blur_score: float
    brightness: float
    brightness_status: str
    contrast: float
    contrast_status: str
    resolution: ResolutionInfo
    quality_status: Literal["EXCELLENT", "ACCEPTABLE", "POOR"]
    quality_score: float = Field(ge=0, le=1)
    feedback: list[str]


class Detection(BaseModel):
    class_id: int = Field(ge=0)
    label: str
    source: Literal["general_yolo", "custom_yolo"]
    confidence: float = Field(ge=0, le=1)
    strength: Strength
    box: BoundingBox


class DetectionSection(BaseModel):
    model: str | None
    version: str | None
    available: bool
    detected_count: int
    detections: list[Detection]


class Observation(BaseModel):
    indicator_type: str
    label: str
    source: Literal["opencv"]
    reliability: Literal["PRELIMINARY_HEURISTIC"]
    box: BoundingBox
    description: str


class DamageAnalysisSection(BaseModel):
    method: str = "OPENCV_HEURISTICS"
    status: str = "PRELIMINARY"
    indicators: list[Observation]
    heuristic_notes: str = "Patterns can come from shadows, joints or surface finishes. Verify on site."


class Suggestion(BaseModel):
    title: str
    description: str
    suggested_category: str
    suggested_priority: str
    source: Source
    label: str
    detection_index: int
    region: str
    confidence: float | None
    strength: Strength | None


class RecommendationSection(BaseModel):
    suggested_category: str
    suggested_priority: str
    suggested_title: str | None
    suggested_description: str | None
    selection: int | None
    confidence: float | None
    damage_severity: Literal["UNASSESSED"]
    requires_human_review: Literal[True]
    reasoning: str


class LegacyDetectionItem(BaseModel):
    label: str
    confidence: float | None = None
    box: BoundingBox
    source: str


class AnalysisResult(BaseModel):
    success: Literal[True] = True
    status: Literal["REVIEW", "UNCERTAIN", "UNKNOWN", "POOR_QUALITY"]
    analyzed_at: datetime
    version: str
    device: str
    image_quality: ImageQualitySection
    object_detection: DetectionSection
    defect_detection: DetectionSection
    damage_analysis: DamageAnalysisSection
    suggestions: list[Suggestion]
    recommendation: RecommendationSection
    warnings: list[str]
    annotated_image: str | None
    processing_time_ms: float = Field(ge=0)
    suggested_category: str
    suggested_priority: str
    damage_severity: str
    confidence: float | None
    summary: str
    detected_items: list[LegacyDetectionItem]


class HealthResponse(BaseModel):
    status: str
    service: str
    version: str
    model_loaded: bool
    device: str
    models: dict
    requests: dict
