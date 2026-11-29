CREATE TABLE exercises (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL CHECK (btrim(name) <> ''),
    muscle_group VARCHAR(50) NOT NULL CHECK (btrim(muscle_group) <> ''),
    equipment VARCHAR(50) NOT NULL CHECK (btrim(equipment) <> ''),
    archived BOOLEAN NOT NULL DEFAULT FALSE
);
