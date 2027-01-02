ALTER TABLE after_sale_assistant_setting
    DROP CHECK chk_after_sale_assistant_mode;

UPDATE after_sale_assistant_setting
SET mode = CASE WHEN mode = 'AUTO' THEN 'SINGLE_AUTO' ELSE 'DISABLED' END;

ALTER TABLE after_sale_assistant_setting
    MODIFY mode VARCHAR(16) NOT NULL DEFAULT 'DISABLED',
    ADD CONSTRAINT chk_after_sale_assistant_mode
        CHECK (mode IN ('PREVIEW', 'SINGLE_AUTO', 'ALL_AUTO', 'DISABLED'));
