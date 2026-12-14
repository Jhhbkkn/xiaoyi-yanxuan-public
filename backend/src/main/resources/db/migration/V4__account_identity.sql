ALTER TABLE app_user MODIFY email VARCHAR(120) NULL;
ALTER TABLE app_user ADD COLUMN phone VARCHAR(11);
ALTER TABLE app_user ADD CONSTRAINT uk_app_user_phone UNIQUE (phone);
