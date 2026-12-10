with hotel as (
    insert into hotels (name, address)
    values ('hotel with reservations', 'address with reservations')
    returning id -- not null
)
insert into rooms (id, hotel_id, number) overriding system value
select room.id,     -- not null
       hotel.id,    -- not null
       room.number  -- not null
from hotel
cross join (values (201, '201'), (202, '202')) as room(id, number);

insert into room_reservations (booking_id, room_id, start_date, end_date, released)
values (100, 201, '2026-12-03', '2026-12-04', true),
       (101, 202, '2026-12-05', '2026-12-06', false);
