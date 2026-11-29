-- Datos de demostracion para habilitar la compra de entradas en CinemaHub.
-- Solo INSERT; no crea, altera ni elimina tablas, columnas, constraints o indices.
-- Seguro de volver a ejecutar: las claves de cine/sala/asiento/funcion evitan duplicados.
-- Revisar y aprobar antes de ejecutarlo en la base desplegada.

BEGIN;

DO $$
BEGIN
    IF (SELECT count(*) FROM movies WHERE title IN (
        'Finding Nemo', 'Jurassic Park', 'Interstellar', 'Inception',
        'Shrek', 'The Matrix', 'Spider-Man: Into the Spider-Verse',
        'Avatar', 'Avengers: Endgame', 'Toy Story', 'Coco', 'The Dark Knight'
    )) <> 12 THEN
        RAISE EXCEPTION 'Se esperaban exactamente las 12 peliculas actuales de cartelera; no se insertaron datos.';
    END IF;
END $$;

-- Sede ficticia claramente identificada como demostracion (sin direccion real).
INSERT INTO cinemas (name, department, province, district, address)
SELECT 'CinemaHub Demo - Trujillo', 'La Libertad', 'Trujillo', 'Demo', 'Ubicacion ficticia para demostracion'
WHERE NOT EXISTS (
    SELECT 1 FROM cinemas WHERE name = 'CinemaHub Demo - Trujillo'
);

-- Una sala estandar con 20 asientos (filas A-D, asientos 1-5).
INSERT INTO rooms (cinema_id, name, type, capacity)
SELECT cinema.id, 'Sala Demo 1', 'STANDARD', 20
FROM cinemas AS cinema
WHERE cinema.id = (
    SELECT id FROM cinemas WHERE name = 'CinemaHub Demo - Trujillo' ORDER BY id LIMIT 1
)
ON CONFLICT (cinema_id, name) DO NOTHING;

INSERT INTO seats (room_id, row_label, seat_number, seat_type)
SELECT room.id, chr(64 + row_number)::varchar(5), seat_number, 'STANDARD'
FROM rooms AS room
CROSS JOIN generate_series(1, 4) AS rows(row_number)
CROSS JOIN generate_series(1, 5) AS seats(seat_number)
WHERE room.cinema_id = (
    SELECT id FROM cinemas WHERE name = 'CinemaHub Demo - Trujillo' ORDER BY id LIMIT 1
)
  AND room.name = 'Sala Demo 1'
ON CONFLICT (room_id, row_label, seat_number) DO NOTHING;

-- Una funcion para cada pelicula actual de cartelera, durante los proximos tres dias.
-- Los horarios no se solapan dentro de la misma sala.
WITH demo_functions (movie_title, day_offset, start_time, end_time) AS (
    VALUES
        ('Finding Nemo',  1, TIME '12:00', TIME '13:40'),
        ('Jurassic Park', 1, TIME '14:00', TIME '16:07'),
        ('Interstellar',  1, TIME '16:30', TIME '19:19'),
        ('Inception',     1, TIME '19:45', TIME '22:13'),
        ('Shrek',         2, TIME '12:00', TIME '13:30'),
        ('The Matrix',    2, TIME '13:50', TIME '16:06'),
        ('Spider-Man: Into the Spider-Verse', 2, TIME '16:30', TIME '18:27'),
        ('Avatar',        2, TIME '18:45', TIME '21:27'),
        ('Avengers: Endgame', 3, TIME '12:00', TIME '15:01'),
        ('Toy Story',     3, TIME '15:30', TIME '16:51'),
        ('Coco',          3, TIME '17:15', TIME '19:00'),
        ('The Dark Knight', 3, TIME '19:30', TIME '22:02')
)
INSERT INTO showtimes (movie_id, room_id, show_date, start_time, end_time, language, format, base_price, status)
SELECT movie.id,
       room.id,
       CURRENT_DATE + demo.day_offset,
       demo.start_time,
       demo.end_time,
       'ES',
       '2D',
       18.00,
       'SCHEDULED'
FROM demo_functions AS demo
JOIN movies AS movie ON movie.title = demo.movie_title
JOIN rooms AS room
  ON room.name = 'Sala Demo 1'
 AND room.cinema_id = (
     SELECT id FROM cinemas WHERE name = 'CinemaHub Demo - Trujillo' ORDER BY id LIMIT 1
 )
ON CONFLICT (room_id, show_date, start_time) DO NOTHING;

COMMIT;

-- Resumen de los datos identificados por este script tras insertarlos.
SELECT
    (SELECT count(*) FROM cinemas WHERE name = 'CinemaHub Demo - Trujillo') AS demo_cinemas,
    (SELECT count(*) FROM rooms room
       JOIN cinemas cinema ON cinema.id = room.cinema_id
       WHERE cinema.name = 'CinemaHub Demo - Trujillo' AND room.name = 'Sala Demo 1') AS demo_rooms,
    (SELECT count(*) FROM seats seat
       JOIN rooms room ON room.id = seat.room_id
       JOIN cinemas cinema ON cinema.id = room.cinema_id
       WHERE cinema.name = 'CinemaHub Demo - Trujillo' AND room.name = 'Sala Demo 1') AS demo_seats,
    (SELECT count(*) FROM showtimes showtime
       JOIN rooms room ON room.id = showtime.room_id
       JOIN cinemas cinema ON cinema.id = room.cinema_id
       WHERE cinema.name = 'CinemaHub Demo - Trujillo' AND room.name = 'Sala Demo 1'
         AND showtime.show_date >= CURRENT_DATE) AS upcoming_demo_showtimes;
