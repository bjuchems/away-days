--liquibase formatted sql
--changeset AwayDays.Project:1796644800
CREATE TABLE tenant (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL UNIQUE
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
    tenant_id UUID NOT NULL REFERENCES tenant(id),
    state VARCHAR(10) NOT NULL,
    pending_profile TEXT,
    pending_tenant UUID REFERENCES tenant(id)
);

CREATE TABLE account_roles (
    account_id UUID NOT NULL REFERENCES account(id) ON DELETE CASCADE,
    role VARCHAR(255) NOT NULL,
    PRIMARY KEY (account_id, role)
);
