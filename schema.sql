-- JReview database.
-- The app runs these same statements itself on startup, so running this file
-- by hand is optional. It is here so you can see the whole schema at a glance.

CREATE DATABASE IF NOT EXISTS jreview;
USE jreview;

CREATE TABLE IF NOT EXISTS reviews (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    text       TEXT        NOT NULL,
    verdict    VARCHAR(10) NOT NULL,  -- VERIFIED, SPAM or TOXIC
    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Handy queries to try in the MySQL shell:
-- SELECT * FROM reviews;
-- SELECT verdict, COUNT(*) FROM reviews GROUP BY verdict;
