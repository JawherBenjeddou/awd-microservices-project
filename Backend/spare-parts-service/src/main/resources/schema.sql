create table if not exists catalogue (
  id bigint primary key, name varchar(120), price decimal(12,2), stock integer, brand varchar(50)
);
insert into catalogue select 101,'Plaquettes avant',120.00,10,'BMW' where not exists (select 1 from catalogue where id=101);
insert into catalogue select 102,'Filtre à huile universel',35.50,25,'*' where not exists (select 1 from catalogue where id=102);
insert into catalogue select 103,'Amortisseur avant',210.00,3,'Audi' where not exists (select 1 from catalogue where id=103);
