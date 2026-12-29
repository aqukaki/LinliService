create table if not exists sys_role (
 id bigint auto_increment primary key, code varchar(32) not null unique, name varchar(40) not null
);
create table if not exists building (
 id bigint auto_increment primary key, code varchar(32) not null unique, name varchar(50) not null unique,
 enabled boolean not null default true, version int not null default 0
);
create table if not exists house (
 id bigint auto_increment primary key, building_id bigint not null, room_no varchar(32) not null,
 enabled boolean not null default true, version int not null default 0,
 unique(building_id,room_no), foreign key(building_id) references building(id)
);
create table if not exists dict_entry (
 id bigint auto_increment primary key, group_code varchar(32) not null, code varchar(32) not null,
 name varchar(50) not null, sort_no int not null default 0, enabled boolean not null default true,
 version int not null default 0, unique(group_code,code)
);
create table if not exists sys_user (
 id bigint auto_increment primary key, username varchar(32) not null unique, name varchar(40) not null,
 password_hash varchar(255) not null, phone varchar(20) not null, role_id bigint not null,
 house_id bigint, status varchar(32) not null, review_note varchar(500), must_change_password boolean not null default false,
 session_version int not null default 0, version int not null default 0,
 created_at datetime(3) not null default current_timestamp(3),
 foreign key(house_id) references house(id), foreign key(role_id) references sys_role(id)
);
create table if not exists operation_event (
 id bigint auto_increment primary key, target_type varchar(32) not null, target_id bigint not null,
 actor_id bigint not null, actor_role varchar(32) not null, action varchar(40) not null,
 from_status varchar(32), to_status varchar(32), note varchar(1000), trace_id varchar(64) not null,
 created_at datetime(3) not null default current_timestamp(3), foreign key(actor_id) references sys_user(id),
 index idx_events(target_type,target_id,created_at)
);
create table if not exists ticket (
 id bigint auto_increment primary key, kind varchar(32) not null, resident_id bigint not null,
 category_id bigint not null, category_name varchar(50) not null, title varchar(100) not null,
 description text not null, location varchar(120), phone varchar(20), status varchar(32) not null default 'PENDING',
 accepted_by bigint, accepted_at datetime(3), result varchar(1000), finished_by bigint, finished_at datetime(3),
 created_at datetime(3) not null default current_timestamp(3), version int not null default 0,
 request_id varchar(64) not null, request_digest char(64) not null, unique(resident_id,request_id),
 foreign key(resident_id) references sys_user(id), foreign key(category_id) references dict_entry(id),
 index idx_ticket_list(kind,status,created_at)
);
create table if not exists repair_review (
 id bigint auto_increment primary key, ticket_id bigint not null unique, score int not null, comment varchar(300),
 created_at datetime(3) not null default current_timestamp(3), foreign key(ticket_id) references ticket(id),
 check (score between 1 and 5)
);
create table if not exists notice (
 id bigint auto_increment primary key, author_id bigint not null, category_id bigint not null,
 category_name varchar(50) not null, title varchar(100) not null, body text not null,
 status varchar(32) not null default 'DRAFT', version int not null default 0,
 created_at datetime(3) not null default current_timestamp(3), published_at datetime(3),
 foreign key(author_id) references sys_user(id), foreign key(category_id) references dict_entry(id),
 index idx_notice(status,published_at)
);
create table if not exists visit (
 id bigint auto_increment primary key, resident_id bigint not null, house_id bigint not null,
 address_snapshot varchar(120) not null, visitor_name varchar(40) not null, visitor_phone varchar(20) not null,
 start_at datetime(3) not null,end_at datetime(3) not null,purpose varchar(200) not null,
 status varchar(32) not null default 'PENDING', reviewer_id bigint,reviewed_at datetime(3),review_note varchar(500),
 cancelled_at datetime(3),created_at datetime(3) not null default current_timestamp(3),version int not null default 0,
 request_id varchar(64) not null,request_digest char(64) not null, unique(resident_id,request_id),
 foreign key(resident_id) references sys_user(id),foreign key(house_id) references house(id),
 index idx_visit(status,start_at)
);
create table if not exists activity (
 id bigint auto_increment primary key, author_id bigint not null, title varchar(100) not null, description text not null,
 location varchar(120) not null, capacity int not null,deadline datetime(3) not null,start_at datetime(3) not null,end_at datetime(3) not null,
 status varchar(32) not null default 'DRAFT',published_at datetime(3),cancel_reason varchar(500),
 version int not null default 0,created_at datetime(3) not null default current_timestamp(3),
 foreign key(author_id) references sys_user(id),check(capacity>0),index idx_activity(status,start_at)
);
create table if not exists enrollment (
 id bigint auto_increment primary key, activity_id bigint not null,resident_id bigint not null,
 status varchar(32) not null,registered_at datetime(3) not null,cancelled_at datetime(3),
 version int not null default 0,created_at datetime(3) not null default current_timestamp(3),
 unique(activity_id,resident_id),foreign key(activity_id) references activity(id),
 foreign key(resident_id) references sys_user(id),index idx_enroll(activity_id,status)
);
create table if not exists idle_item (
 id bigint auto_increment primary key,owner_id bigint not null,category_id bigint not null,category_name varchar(50) not null,
 name varchar(80) not null,condition_text varchar(80) not null,description text not null,
 status varchar(32) not null default 'PENDING',reviewer_id bigint,reviewed_at datetime(3),review_note varchar(500),
 listed_at datetime(3),offline_reason varchar(500),completed_at datetime(3),version int not null default 0,
 created_at datetime(3) not null default current_timestamp(3),request_id varchar(64) not null,request_digest char(64) not null,
 unique(owner_id,request_id),foreign key(owner_id) references sys_user(id),foreign key(category_id) references dict_entry(id),
 index idx_item(status,category_id,created_at)
);
create table if not exists item_intent (
 id bigint auto_increment primary key,item_id bigint not null,applicant_id bigint not null,message varchar(200),
 status varchar(32) not null,applied_at datetime(3) not null,selected_at datetime(3),version int not null default 0,
 created_at datetime(3) not null default current_timestamp(3),
 selected_item_id bigint generated always as (case when status='SELECTED' then item_id else null end),
 unique(selected_item_id),unique(item_id,applicant_id),foreign key(item_id) references idle_item(id),
 foreign key(applicant_id) references sys_user(id)
);
