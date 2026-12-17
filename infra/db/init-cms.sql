-- FTW-58: runs only once, when PostgreSQL creates its data folder.
-- The headless CMS (Strapi) keeps its content in its own database, apart from the business data.
-- On an existing volume, create it by hand once:
--   docker compose exec postgres psql -U "$POSTGRES_USER" -d postgres -c "CREATE DATABASE fleetpulse_cms"
CREATE DATABASE fleetpulse_cms;
