DELETE FROM registration.place_photos photo
WHERE photo.photo_reference IS NOT NULL
  AND photo.id NOT IN (
    SELECT MIN(kept.id)
    FROM registration.place_photos kept
    WHERE kept.photo_reference IS NOT NULL
    GROUP BY kept.place_id, kept.photo_reference
  );

CREATE UNIQUE INDEX IF NOT EXISTS place_photos_place_reference_uidx
    ON registration.place_photos (place_id, photo_reference)
    WHERE photo_reference IS NOT NULL;
