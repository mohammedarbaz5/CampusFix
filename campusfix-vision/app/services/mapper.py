"""Draft one issue per selected region. Never promote context into damage."""

CATEGORIES = ["ELECTRICAL", "PLUMBING", "CIVIL", "HVAC", "IT_NETWORK",
              "FURNITURE", "CLEANLINESS", "SAFETY", "OTHER"]
# In dataset ID order. Priorities are advisory review queues, independent of scores.
DEFECTS = {
    "structural_damage": ("CIVIL", "MEDIUM", "wall or surface damage"),
    "water_damage": ("PLUMBING", "MEDIUM", "water staining or moisture"),
    "electrical_damage": ("ELECTRICAL", "HIGH", "electrical fixture damage"),
    "furniture_damage": ("FURNITURE", "MEDIUM", "furniture damage"),
    "ceiling_damage": ("CIVIL", "MEDIUM", "ceiling damage"),
}
OBSERVATIONS = {
    "wall_crack": ("CIVIL", "MEDIUM", "irregular surface line"),
    "seepage": ("PLUMBING", "MEDIUM", "patch of discoloration"),
}
ASSETS = {
    "FURNITURE": ["chair", "bench", "couch", "bed", "dining table"],
    "PLUMBING": ["sink", "toilet"],
    "IT_NETWORK": ["laptop", "keyboard", "mouse", "tv"],
    "ELECTRICAL": ["microwave", "oven", "refrigerator"],
}
CONTEXT = {label: (category, "MEDIUM", label) for category, labels in ASSETS.items() for label in labels}
CATEGORY_MAPPING = {k: v[:2] for k, v in {**DEFECTS, **OBSERVATIONS, **CONTEXT}.items()}


def position(box, resolution):
    x = (box["x1"] + box["x2"]) / (2 * resolution["width"])
    y = (box["y1"] + box["y2"]) / (2 * resolution["height"])
    return ("upper", "middle", "lower")[min(2, int(3*y))] + " " + ("left", "center", "right")[min(2, int(3*x))]


def suggestions(objects, indicators, quality, defects):
    if quality["quality_status"] == "POOR":
        return []
    drafts = []
    for items, mapping in ((defects, DEFECTS), (indicators, OBSERVATIONS), (objects, CONTEXT)):
        for index, item in enumerate(items):
            label = item["label"]
            if label not in mapping:
                continue
            category, priority, subject = mapping[label]
            region = position(item["box"], quality["resolution"])
            count = sum(d["label"] == label for d in items)
            if mapping is DEFECTS:
                title = f"Possible {subject}"
                text = f"The photo shows possible {subject} in the {region} area."
                if label == "water_damage":
                    text += " An active leak needs confirmation."
                if label == "furniture_damage":
                    box = item["box"]
                    for obj in objects:
                        b = obj["box"]
                        if obj["label"] in ASSETS["FURNITURE"] and (
                            b["x1"] <= (box["x1"]+box["x2"])/2 <= b["x2"] and
                            b["y1"] <= (box["y1"]+box["y2"])/2 <= b["y2"]
                        ):
                            text += f" The marked region overlaps a detected {obj['label']}."
                            break
            elif mapping is OBSERVATIONS:
                title = f"Check {subject}"
                text = f"Please inspect the {subject} in the {region} of the photo. Its cause is unclear."
            else:
                title = f"{subject.capitalize()} inspection request"
                text = f"Please inspect the {subject} in the {region} of the photo."
            if count > 1:
                text += f" The photo contains {count} similar marked areas."
            drafts.append(dict(title=title, description=text, suggested_category=category,
                               suggested_priority=priority, source=item["source"], label=label,
                               detection_index=index, region=region, confidence=item.get("confidence"),
                               strength=item.get("strength")))
    return drafts


def build_recommendation(objects, indicators, quality, drafts=None):
    drafts = drafts or []
    strong = [d for d in drafts if d["source"] == "custom_yolo" and d["strength"] == "strong"]
    primary = strong[0] if len(strong) == 1 and quality["quality_status"] != "POOR" else None
    reason = "No supported infrastructure issue could be confidently identified. You can describe the issue manually."
    if quality["quality_status"] == "POOR":
        reason = "This photo may be difficult to assess. Retake it or describe the issue manually."
    elif primary:
        reason = primary["description"]
    elif len(strong) > 1:
        reason = "Several possible issues are marked. Choose one to report or enter your own details."
    elif indicators or any(d["source"] == "custom_yolo" for d in drafts):
        reason = "The marked areas need review. Choose a suggestion only if it matches what you saw."
    elif objects and drafts:
        reason = "The photo shows objects. Describe what needs attention or select an inspection request."
    return dict(suggested_category=primary["suggested_category"] if primary else "OTHER",
                suggested_priority=primary["suggested_priority"] if primary else "MEDIUM",
                suggested_title=primary["title"] if primary else None,
                suggested_description=primary["description"] if primary else None,
                selection=drafts.index(primary) if primary else None,
                confidence=primary["confidence"] if primary else None,
                damage_severity="UNASSESSED", requires_human_review=True, reasoning=reason)
