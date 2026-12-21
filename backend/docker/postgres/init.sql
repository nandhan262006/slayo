-- One database per service = one boundary per service.
-- Services NEVER touch each other's DB. They talk over HTTP (or Redis).
CREATE DATABASE slayo_auth;
CREATE DATABASE slayo_events;
CREATE DATABASE slayo_guests;
CREATE DATABASE slayo_gallery;
CREATE DATABASE slayo_notifications;
