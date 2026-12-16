-- InternMeet Web ilk şema
-- İş kurallarının bir kısmı veritabanı seviyesinde de korunur (benzersizlik ve kontroller).

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    full_name     VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(32)  NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'CAREER_CENTER', 'COMPANY', 'STUDENT'))
);

CREATE TABLE companies (
    id               BIGSERIAL PRIMARY KEY,
    owner_id         BIGINT       NOT NULL REFERENCES users (id),
    name             VARCHAR(255) NOT NULL,
    city             VARCHAR(255),
    description      VARCHAR(2000),
    status           VARCHAR(32)  NOT NULL,
    rejection_reason VARCHAR(1000),
    CONSTRAINT uk_companies_owner UNIQUE (owner_id),
    CONSTRAINT ck_companies_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE TABLE cvs (
    id              BIGSERIAL PRIMARY KEY,
    student_id      BIGINT NOT NULL REFERENCES users (id),
    full_name       VARCHAR(255),
    email           VARCHAR(255),
    phone           VARCHAR(50),
    university      VARCHAR(255),
    department      VARCHAR(255),
    graduation_year INTEGER,
    about           VARCHAR(2000),
    CONSTRAINT uk_cvs_student UNIQUE (student_id)
);

CREATE TABLE cv_skills (
    cv_id    BIGINT       NOT NULL REFERENCES cvs (id) ON DELETE CASCADE,
    position INTEGER      NOT NULL,
    skill    VARCHAR(100) NOT NULL,
    PRIMARY KEY (cv_id, position)
);

CREATE TABLE listings (
    id          BIGSERIAL PRIMARY KEY,
    company_id  BIGINT       NOT NULL REFERENCES companies (id),
    title       VARCHAR(255) NOT NULL,
    description VARCHAR(2000),
    city        VARCHAR(255),
    quota       INTEGER      NOT NULL,
    deadline    DATE         NOT NULL,
    status      VARCHAR(32)  NOT NULL,
    CONSTRAINT ck_listings_quota CHECK (quota >= 1),
    CONSTRAINT ck_listings_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED'))
);
CREATE INDEX ix_listings_company ON listings (company_id);
CREATE INDEX ix_listings_status ON listings (status);

CREATE TABLE applications (
    id         BIGSERIAL PRIMARY KEY,
    listing_id BIGINT                   NOT NULL REFERENCES listings (id),
    student_id BIGINT                   NOT NULL REFERENCES users (id),
    status     VARCHAR(32)              NOT NULL,
    applied_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    -- Kural 4: öğrenci aynı ilana yalnızca bir kez başvurabilir
    CONSTRAINT uk_applications_listing_student UNIQUE (listing_id, student_id),
    CONSTRAINT ck_applications_status CHECK (status IN ('PENDING', 'IN_REVIEW', 'INTERVIEW', 'ACCEPTED', 'REJECTED', 'WITHDRAWN'))
);
CREATE INDEX ix_applications_student ON applications (student_id);
