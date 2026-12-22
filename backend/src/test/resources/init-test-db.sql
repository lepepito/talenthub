-- Même découpage qu'en production : un propriétaire (migrations) et un compte applicatif limité.
CREATE ROLE talenthub_app LOGIN PASSWORD 'talenthub_app' NOSUPERUSER NOBYPASSRLS;
