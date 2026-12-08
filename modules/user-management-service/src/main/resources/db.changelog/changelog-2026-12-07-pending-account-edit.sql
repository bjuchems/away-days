--liquibase formatted sql
--changeset AwayDays.Project:1796644801
ALTER TABLE account ADD COLUMN pending_profile TEXT;
ALTER TABLE account ADD COLUMN pending_tenant UUID REFERENCES tenant(id);
