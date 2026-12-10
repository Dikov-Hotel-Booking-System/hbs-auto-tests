with hotel as (
    insert into hotels (name, address)
    values ('hotel with reservations', 'address with reservations')
    returning id -- not null
)
insert into rooms (id, hotel_id, number, available, times_booked) overriding system value
select room.id,           -- not null
       hotel.id,          -- not null
       room.number,       -- not null
       room.available,    -- not null
       room.times_booked  -- not null
from hotel
cross join (values
    (201, '201', false, 1),
    (202, '202', true, 2),
    (203, '203', true, 1),
    (204, '204', true, 0),
    (205, '205', true, 0),
    (206, '206', true, 1)
) as room(id, number, available, times_booked);

insert into room_reservations (booking_id, room_id, start_date, end_date, released)
values (100, 201, '2026-12-03', '2026-12-04', true),
       (101, 202, '2026-12-05', '2026-12-06', false),
       (104, 203, '2026-12-05', '2026-12-06', true),
       (105, 206, '2026-12-21', '2026-12-22', false);
