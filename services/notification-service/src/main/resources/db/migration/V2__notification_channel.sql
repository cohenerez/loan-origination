-- A loan event can now be sent by email, by SMS or both: one row per event and channel.
-- Existing rows were all emails.
ALTER TABLE notification ADD COLUMN channel VARCHAR(5) DEFAULT 'EMAIL' NOT NULL;
ALTER TABLE notification DROP CONSTRAINT uq_notification_event_uuid;
ALTER TABLE notification ADD CONSTRAINT uq_notification_event_channel UNIQUE (event_uuid, channel);
ALTER TABLE notification ADD CONSTRAINT ck_notification_channel CHECK (channel IN ('EMAIL', 'SMS'));
