-- Keep transcribed scalar ratios without the old four-decimal truncation.
-- Original text, JSON snapshots, shared scopes and account data stay unchanged.
ALTER TABLE source_major_field MODIFY COLUMN numeric_value DECIMAL(30,12);

-- Restore only existing numeric helper values whose literal source is an exact
-- nonnegative scalar. Do not derive ratios or parse annotated/shared values.
UPDATE source_major_field
SET numeric_value = CASE WHEN raw_value REGEXP '^[0-9]+([.][0-9]{1,12})?$'
                        THEN CAST(raw_value AS DECIMAL(30,12)) ELSE numeric_value END
WHERE numeric_value IS NOT NULL
  AND shared_key IS NULL
  AND raw_value REGEXP '^[0-9]+([.][0-9]{1,12})?$'
  AND numeric_value <> CASE WHEN raw_value REGEXP '^[0-9]+([.][0-9]{1,12})?$'
                           THEN CAST(raw_value AS DECIMAL(30,12)) ELSE numeric_value END;
