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

create table if not exists notification (
 id bigint auto_increment primary key, recipient_id bigint not null, category varchar(20) not null,
 summary varchar(160) not null, link varchar(180) not null, read_at datetime(3),
 created_at datetime(3) not null default current_timestamp(3),
 foreign key(recipient_id) references sys_user(id), index idx_messages(recipient_id,read_at,id)
);
create table if not exists community_post (
 id bigint auto_increment primary key, resident_id bigint not null, kind varchar(12) not null,
 title varchar(80) not null, description varchar(1000) not null, location varchar(100) not null,
 category varchar(30) not null, happened_at datetime(3), status varchar(20) not null default 'PENDING',
 reason varchar(500), selected_id bigint, owner_done boolean not null default false,
 partner_done boolean not null default false, thanks varchar(300), version int not null default 0,
 request_id varchar(64) not null, request_digest char(64) not null, unique(resident_id,request_id),
 created_at datetime(3) not null default current_timestamp(3),
 foreign key(resident_id) references sys_user(id), index idx_posts(kind,status,id)
);
create table if not exists post_reply (
 id bigint auto_increment primary key, post_id bigint not null, resident_id bigint not null,
 message varchar(300) not null, status varchar(20) not null default 'PENDING',
 created_at datetime(3) not null default current_timestamp(3), unique(post_id,resident_id),
 foreign key(post_id) references community_post(id), foreign key(resident_id) references sys_user(id)
);
create table if not exists facility (
 id bigint auto_increment primary key, name varchar(80) not null unique, location varchar(100) not null,
 enabled boolean not null default true
);
create table if not exists facility_slot (
 id bigint auto_increment primary key, facility_id bigint not null, start_at datetime(3) not null,
 end_at datetime(3) not null, capacity int not null, enabled boolean not null default true,
 foreign key(facility_id) references facility(id),index idx_slot(facility_id,start_at),check(capacity>0)
);
create table if not exists facility_booking (
 id bigint auto_increment primary key, slot_id bigint not null, resident_id bigint not null,
 status varchar(20) not null, created_at datetime(3) not null default current_timestamp(3),
 unique(slot_id,resident_id), foreign key(slot_id) references facility_slot(id),
 foreign key(resident_id) references sys_user(id)
);
create table if not exists attachment (
 id bigint auto_increment primary key, target_type varchar(20) not null,target_id bigint not null,
 author_id bigint not null, content mediumblob not null, foreign key(author_id) references sys_user(id),
 index idx_attachment(target_type,target_id)
);
create table if not exists activity_checkin (
 enrollment_id bigint primary key, staff_id bigint not null, checked_at datetime(3) not null,
 foreign key(enrollment_id) references enrollment(id),foreign key(staff_id) references sys_user(id)
);
create table if not exists activity_review (
 enrollment_id bigint primary key, score int not null, comment varchar(300),
 foreign key(enrollment_id) references activity_checkin(enrollment_id),check(score between 1 and 5)
);
create table if not exists ticket_reminder (
 id bigint auto_increment primary key,ticket_id bigint not null,created_at datetime(3) not null,
 foreign key(ticket_id) references ticket(id),index idx_reminder(ticket_id,created_at)
);

create table if not exists direct_message (
 id bigint auto_increment primary key, sender_id bigint not null, recipient_id bigint not null,
 body varchar(1000) not null, request_id varchar(64) not null,
 created_at datetime(3) not null default current_timestamp(3), read_at datetime(3),
 foreign key(sender_id) references sys_user(id), foreign key(recipient_id) references sys_user(id),
 check(sender_id<>recipient_id), unique(sender_id,request_id),
 index idx_dm_pair(sender_id,recipient_id,id), index idx_dm_unread(recipient_id,read_at,sender_id)
);
create table if not exists chat_clear (
 owner_id bigint not null, peer_id bigint not null, last_id bigint not null,
 primary key(owner_id,peer_id), check(owner_id<>peer_id),
 foreign key(owner_id) references sys_user(id), foreign key(peer_id) references sys_user(id)
);
create table if not exists chat_group (
 id bigint auto_increment primary key, name varchar(40) not null, owner_id bigint not null,
 created_at datetime(3) not null default current_timestamp(3),
 foreign key(owner_id) references sys_user(id)
);
create table if not exists chat_group_member (
 group_id bigint not null, user_id bigint not null, last_read_id bigint not null default 0,
 joined_at datetime(3) not null default current_timestamp(3),
 primary key(group_id,user_id),
 foreign key(group_id) references chat_group(id), foreign key(user_id) references sys_user(id)
);
create table if not exists chat_group_message (
 id bigint auto_increment primary key, group_id bigint not null, sender_id bigint not null,
 body varchar(1000) not null, request_id varchar(64) not null,
 created_at datetime(3) not null default current_timestamp(3),
 foreign key(group_id) references chat_group(id), foreign key(sender_id) references sys_user(id),
 unique(sender_id,request_id), index idx_group_msg(group_id,id)
);
create table if not exists profile_avatar (
 id bigint auto_increment primary key, user_id bigint not null unique, content mediumblob not null,
 foreign key(user_id) references sys_user(id)
);
create table if not exists recovery_code (
 user_id bigint primary key, code_hash varchar(100) not null, expires_at datetime(3) not null,
 session_version int not null, foreign key(user_id) references sys_user(id)
);
create table if not exists name_request (
 id bigint auto_increment primary key, user_id bigint not null, original_name varchar(40) not null,
 requested_name varchar(40) not null, status varchar(16) not null default 'PENDING',
 reason varchar(300), reviewer_id bigint, reviewed_at datetime(3),
 created_at datetime(3) not null default current_timestamp(3),
 foreign key(user_id) references sys_user(id), foreign key(reviewer_id) references sys_user(id),
 index idx_name_pending(status,user_id)
);

create table if not exists recovery_device (
 user_id bigint primary key, token_hash varchar(255) not null, expires_at datetime(3) not null,
 session_version int not null, foreign key(user_id) references sys_user(id)
);
create table if not exists recovery_callback (
 user_id bigint primary key, requested_at datetime(3) not null, session_version int not null,
 foreign key(user_id) references sys_user(id)
);
