-- 사진 앞뒤의 문단을 순서대로 저장한다. 기존 글은 빈 배열로 구분한다.
alter table posts add column paragraphs text[] not null default '{}';
