UPDATE bus SET capacity = 75 WHERE capacity > 75;
ALTER TABLE bus ADD CONSTRAINT ck_bus_capacity_max CHECK (capacity <= 75);
