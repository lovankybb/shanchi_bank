-- Khởi tạo database cho Keycloak
CREATE USER keycloak WITH PASSWORD 'keycloak_secret';
CREATE DATABASE keycloak_db OWNER keycloak;
GRANT ALL PRIVILEGES ON DATABASE keycloak_db TO keycloak;

-- Khởi tạo database cho Core Bank (Shanchi Bank)
CREATE DATABASE shanchi_bank_db;

-- Kích hoạt extension UUID trên shanchi_bank_db
\c shanchi_bank_db;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
