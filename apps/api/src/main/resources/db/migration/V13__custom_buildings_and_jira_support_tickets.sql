-- Society OS V13: Custom Building Naming in Onboarding + Jira-Style Escalation & Support Tickets

ALTER TABLE platform_onboarding_draft
    ADD COLUMN IF NOT EXISTS building_names_json JSONB NOT NULL DEFAULT '[]'::jsonb;

ALTER TABLE platform_support_ticket
    ADD COLUMN IF NOT EXISTS issue_type          VARCHAR(40) NOT NULL DEFAULT 'SUPPORT',
    ADD COLUMN IF NOT EXISTS description         TEXT,
    ADD COLUMN IF NOT EXISTS steps_to_reproduce  TEXT,
    ADD COLUMN IF NOT EXISTS module_area         VARCHAR(80),
    ADD COLUMN IF NOT EXISTS environment_info    VARCHAR(255),
    ADD COLUMN IF NOT EXISTS evidences_json      JSONB       NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS comments_json       JSONB       NOT NULL DEFAULT '[]'::jsonb;
