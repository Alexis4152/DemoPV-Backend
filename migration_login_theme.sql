-- ============================================================
--  Boutique POS — Migración: tema de temporada del login
--  DB: safety_bmw_test  |  host: localhost
--  Run: psql -U postgres -d safety_bmw_test -f migration_login_theme.sql
--
--  Interruptor global (solo SUPER_ADMIN, en Mantenimiento) para mostrar en el login el tema
--  del mes o el ticket azul Nexora sin adornos. Si la tabla está vacía se considera
--  ACTIVADO; la fila se crea la primera vez que alguien lo cambia (ver LoginThemeService).
--  Con spring.jpa.hibernate.ddl-auto=update Hibernate lo crea solo; este script es para
--  ambientes sin ddl-auto. Idempotente.
-- ============================================================

CREATE TABLE IF NOT EXISTS login_theme_config (
    id                 BIGSERIAL PRIMARY KEY,
    seasonal_enabled   BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at         TIMESTAMP(6),
    updated_by_user_id BIGINT REFERENCES users(id)
);
