-- Run before deployment when Hibernate schema updates are disabled.
ALTER TABLE iot_devices
    ADD COLUMN IF NOT EXISTS physical_installed BOOLEAN DEFAULT FALSE;

UPDATE iot_devices SET physical_installed = FALSE WHERE physical_installed IS NULL;
ALTER TABLE iot_devices ALTER COLUMN physical_installed SET DEFAULT FALSE;
ALTER TABLE iot_devices ALTER COLUMN physical_installed SET NOT NULL;

-- The seeded A101 device is the only physical meter in the current demo setup.
UPDATE iot_devices
SET physical_installed = TRUE
WHERE device_id = 'ESP32_IOT_01' AND UPPER(room_code) = 'A101';
