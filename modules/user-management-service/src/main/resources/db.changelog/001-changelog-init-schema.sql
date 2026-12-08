--liquibase formatted sql
--changeset AwayDays.Project:1796644800
CREATE TABLE tenant (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL UNIQUE,
    CHECK ((id = '00000000-0000-4000-8000-000000000001') = (name = 'SYSTEM'))
);
CREATE TABLE account (
    id UUID PRIMARY KEY,
    subject UUID UNIQUE,
    username VARCHAR(255) NOT NULL,
    login_key VARCHAR(255) NOT NULL UNIQUE,
    first_name VARCHAR(255),
    last_name VARCHAR(255),
    job_title VARCHAR(255),
    notes VARCHAR(4000),
    email VARCHAR(255),
    administrator BOOLEAN NOT NULL,
    tenant_id UUID NOT NULL REFERENCES tenant(id),
    state VARCHAR(10) NOT NULL CHECK (state IN ('CREATING', 'ACTIVE', 'RENAMING', 'DELETING')),
    CHECK (tenant_id <> '00000000-0000-4000-8000-000000000001' OR administrator)
);
