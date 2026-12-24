create table if not exists business_profiles(
  id varchar(36) primary key, owner_id bigint, name varchar(100), type varchar(40),
  status varchar(20), verified boolean, city varchar(60)
);
insert into business_profiles
select 'aaaaaaaa-0000-0000-0000-000000000001',1,'Atelier Atlas','GARAGE','ACTIVE',true,'Tunis'
where not exists (select 1 from business_profiles where id='aaaaaaaa-0000-0000-0000-000000000001');
insert into business_profiles
select 'aaaaaaaa-0000-0000-0000-000000000002',1,'Garage du Port','GARAGE','ACTIVE',true,'Sousse'
where not exists (select 1 from business_profiles where id='aaaaaaaa-0000-0000-0000-000000000002');
