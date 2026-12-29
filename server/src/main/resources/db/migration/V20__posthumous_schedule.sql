-- 사후 글은 사망이 확인된 뒤에만 공개한다 (이용약관 제2조).

-- 사망 확인 시각. 운영자가 확인 절차를 마치고 POST /internal/deceased/{handle} 로 남긴다. null = 확인된 적 없음.
alter table profiles add column deceased_at timestamptz;

-- "사망 확인 후 N일 뒤 공개". 날짜를 직접 고른 글은 null 이고 publish_at 을 쓴다.
alter table posts add column publish_after_days int check (publish_after_days between 0 and 36500);
