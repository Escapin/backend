-- La base se crée à part (psql ne peut pas changer de base au milieu d'un script sans \c) :
--   CREATE DATABASE escapin;
--   \c escapin

-- Nécessaire pour le type GEOGRAPHY
CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TYPE visibilite_type AS ENUM ('friends', 'private', 'public');
CREATE TYPE provider_type AS ENUM ('google', 'github', 'apple', 'us');
CREATE TYPE media_kind AS ENUM ('avatar', 'banner', 'pin_photo', 'voyage_cover');

CREATE TABLE users (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    pseudo text NOT NULL,
    email text,
    password_hash text,
    name text,
    surname text,
    ville_origine text,
    avatar_media_id uuid,
    banner_media_id uuid,
    cgu_accepted_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX users_pseudo_lower_key ON users (lower(pseudo));
CREATE UNIQUE INDEX users_email_lower_key ON users (lower(email)) WHERE email IS NOT NULL;

ALTER TABLE users
    ADD CONSTRAINT users_pseudo_format CHECK (pseudo ~ '^[A-Za-z0-9_.]{3,30}$');

CREATE TABLE auth_provider (
    id_user BIGINT NOT NULL REFERENCES users(id),
    provider provider_type NOT NULL,
    provider_uid text NOT NULL,
    PRIMARY KEY (provider, provider_uid)
);

CREATE TABLE media (
    id uuid NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    owner_user_id BIGINT NOT NULL REFERENCES users(id),
    kind media_kind NOT NULL,
    storage_key text NOT NULL,
    thumbnail_key text,
    width integer NOT NULL CHECK (width > 0),
    height integer NOT NULL CHECK (height > 0),
    size_bytes integer NOT NULL CHECK (size_bytes > 0),
    mime_type text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX media_owner_kind_idx ON media (owner_user_id, kind);

ALTER TABLE users
    ADD CONSTRAINT users_avatar_media_fk FOREIGN KEY (avatar_media_id) REFERENCES media(id) ON DELETE SET NULL,
    ADD CONSTRAINT users_banner_media_fk FOREIGN KEY (banner_media_id) REFERENCES media(id) ON DELETE SET NULL;

CREATE TABLE voyage (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_user BIGINT NOT NULL REFERENCES users(id),
    titre text NOT NULL,
    date_debut date,
    date_fin date,
    id_image_cover uuid REFERENCES media(id) ON DELETE SET NULL
);

CREATE TABLE pin (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_user BIGINT NOT NULL REFERENCES users(id),
    id_voyage BIGINT REFERENCES voyage(id),
    titre text NOT NULL,
    description_pin text,
    lieux text,
    country_code text,
    latitude double precision NOT NULL,
    longitude double precision NOT NULL,
    -- Point géographique calculé automatiquement depuis lat/long (pour les requêtes de distance PostGIS)
    geom GEOGRAPHY(Point, 4326) GENERATED ALWAYS AS (
        ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography
    ) STORED,
    date_pin date NOT NULL DEFAULT CURRENT_DATE,
    visibilite visibilite_type NOT NULL,
    favori boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE pin_media (
    id_pin BIGINT NOT NULL REFERENCES pin(id) ON DELETE CASCADE,
    id_media uuid NOT NULL REFERENCES media(id) ON DELETE CASCADE,
    position smallint NOT NULL DEFAULT 0,
    PRIMARY KEY (id_pin, id_media)
);

CREATE INDEX pin_media_pin_position_idx ON pin_media (id_pin, position);

CREATE TABLE liste_amis (
    id_sender BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    id_receiver BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status varchar(20) NOT NULL DEFAULT 'En_attente'
                CHECK (status IN ('En_attente', 'Accepte')),
    friendship_start_at  timestamptz ,
    PRIMARY KEY (id_sender, id_receiver),
    CHECK (id_sender <> id_receiver)
);

CREATE TABLE pin_participant (
    id_pin BIGINT NOT NULL REFERENCES pin(id),
    id_user BIGINT NOT NULL REFERENCES users(id),
    PRIMARY KEY (id_pin, id_user)
);

CREATE TABLE refreshtokens (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_user BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash text NOT NULL UNIQUE,
    device_name text,
    expires_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    revoked_at timestamptz
);

-- Pour retrouver vite les sessions d'un utilisateur (ex. : « déconnecter tous mes appareils »)
CREATE INDEX refreshtokens_id_user_idx ON refreshtokens (id_user);
