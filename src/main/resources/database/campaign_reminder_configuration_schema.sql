-- Apply before deployment when ddl-auto=validate; ddl-auto=update creates these tables automatically.
CREATE TABLE IF NOT EXISTS campaign_reminder_configurations (
    id VARCHAR(30) PRIMARY KEY
);
CREATE TABLE IF NOT EXISTS campaign_reminder_milestones (
    configuration_id VARCHAR(30) NOT NULL REFERENCES campaign_reminder_configurations(id),
    display_order INTEGER NOT NULL,
    days_before INTEGER NOT NULL CHECK (days_before > 0),
    PRIMARY KEY (configuration_id, display_order)
);
-- An absent DEFAULT configuration uses 14, 30, 45 days in the application.
