-- La base se crée à part (psql ne peut pas changer de base au milieu d'un script sans \c) :
--   CREATE DATABASE escapin;
--   \c escapin

-- Nécessaire pour le type GEOGRAPHY
CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TYPE visibility_type AS ENUM ('friends', 'private', 'public');
CREATE TYPE provider_type AS ENUM ('google', 'github', 'apple', 'us');

CREATE TABLE users (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username text NOT NULL,
    email text,
    password_hash text,
    name text,
    surname text,
    home_city text,
    profile_picture_url text,
    banner_picture_url text,
    terms_accepted_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX users_username_lower_key ON users (lower(username));
CREATE UNIQUE INDEX users_email_lower_key ON users (lower(email)) WHERE email IS NOT NULL;

ALTER TABLE users
    ADD CONSTRAINT users_username_format CHECK (username ~ '^[A-Za-z0-9_.]{3,30}$');

CREATE TABLE auth_provider (
    user_id BIGINT NOT NULL REFERENCES users(id),
    provider provider_type NOT NULL,
    provider_uid text NOT NULL,
    PRIMARY KEY (provider, provider_uid)
);

-- Créée avant pin car pin la référence ; la FK vers images est ajoutée plus bas
CREATE TABLE trip (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    title text NOT NULL,
    start_date date,
    end_date date,
    cover_image_id BIGINT
);

CREATE TABLE pin (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    trip_id BIGINT REFERENCES trip(id),
    title text NOT NULL,
    description text,
    place text,
    country_code text,
    latitude double precision NOT NULL,
    longitude double precision NOT NULL,
    -- Point géographique calculé automatiquement depuis lat/long (pour les requêtes de distance PostGIS)
    geom GEOGRAPHY(Point, 4326) GENERATED ALWAYS AS (
        ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography
    ) STORED,
    pin_date date NOT NULL DEFAULT CURRENT_DATE,
    visibility visibility_type NOT NULL,
    favorite boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE images (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    pin_id BIGINT NOT NULL REFERENCES pin(id),
    picture_url text NOT NULL,
    position smallint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now()
);

ALTER TABLE trip
    ADD CONSTRAINT trip_cover_image_fk FOREIGN KEY (cover_image_id) REFERENCES images(id);

CREATE TABLE friendship (
    user_id BIGINT NOT NULL REFERENCES users(id),
    friend_id BIGINT NOT NULL REFERENCES users(id),
    status varchar(8) NOT NULL CHECK (status IN ('accepted', 'rejected')),
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, friend_id),
    CHECK (user_id <> friend_id)
);

CREATE TABLE pin_participant (
    pin_id BIGINT NOT NULL REFERENCES pin(id),
    user_id BIGINT NOT NULL REFERENCES users(id),
    PRIMARY KEY (pin_id, user_id)
);

-- Une session = un appareil connecté. L'access token porte son id (claim `sid`) :
-- révoquer la session (logout) coupe l'accès tout de suite, sans attendre l'expiration du JWT.
CREATE TABLE session (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    device_name text,
    created_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz
);

-- Pour « déconnecter tous mes appareils »
CREATE INDEX session_user_id_idx ON session (user_id);

-- Seul le hash SHA-256 est stocké : une fuite de la base ne donne aucun jeton utilisable.
-- Chaque refresh consomme le jeton (used_at) et en crée un nouveau dans la même session.
-- Un jeton déjà consommé qui revient = vol probable : toute la session est révoquée.
CREATE TABLE refresh_token (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    session_id BIGINT NOT NULL REFERENCES session(id) ON DELETE CASCADE,
    token_hash text NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX refresh_token_session_id_idx ON refresh_token (session_id);
