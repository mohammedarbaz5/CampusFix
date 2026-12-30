-- Retain existing free-text and legacy site records. The API requires a current ID on every new complaint.
ALTER TABLE campus_complaints ADD CONSTRAINT complaint_structured_location CHECK (
    CASE body::jsonb #>> '{location,buildingId}'
      WHEN 'CANTEEN' THEN (body::jsonb #>> '{location,floorId}') IS NULL
                       AND (body::jsonb #>> '{location,room}') IS NULL
      WHEN 'MASJID_HALL' THEN (body::jsonb #>> '{location,floorId}') IS NULL
                           AND (body::jsonb #>> '{location,room}') IS NULL
      ELSE CASE WHEN body::jsonb #>> '{location,buildingId}' IN ('FIRST_YEAR_BLOCK','MAIN_BLOCK')
           THEN ((body::jsonb #>> '{location,floorId}') IN ('GROUND_FLOOR','FIRST_FLOOR','SECOND_FLOOR','THIRD_FLOOR')
                 AND jsonb_typeof(body::jsonb #> '{location,room}') = 'string'
                 AND length(body::jsonb #>> '{location,room}') BETWEEN 1 AND 32
                 AND (body::jsonb #>> '{location,room}') ~ '^[A-Z0-9]+([/-][A-Z0-9]+)*$') IS TRUE
           ELSE true END
    END
);
