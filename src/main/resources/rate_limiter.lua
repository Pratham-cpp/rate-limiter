-- Token bucket. Runs inside Redis as one step: no other command can run in between.
--
-- KEYS[1]  the bucket
-- ARGV[1]  limit: how many requests fit in a full bucket
-- ARGV[2]  window in milliseconds: how long an empty bucket takes to fill up
--
-- Refilling "limit / window" tokens per millisecond gives fractions, and fractions get rounded.
-- So the bucket counts credit instead, in whole numbers only:
--   every millisecond adds   `limit` credit
--   every request costs      `window` credit
--   a full bucket holds      `limit * window` credit, which is exactly `limit` requests
local limit = tonumber(ARGV[1])
local window = tonumber(ARGV[2])
local full = limit * window

-- Redis' own clock, because the clocks of several app servers may disagree.
local time = redis.call('TIME') -- { seconds, microseconds }
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)

-- A key that does not exist is a visitor we have not seen lately: a full bucket.
local saved = redis.call('HMGET', KEYS[1], 'credit', 'at')
local credit = tonumber(saved[1] or full)
local at = tonumber(saved[2] or now)

-- Add what came in since the last allowed request. max: a clock can be set back. min: a bucket cannot overflow.
credit = math.min(full, credit + math.max(0, now - at) * limit)

if credit < window then
	-- Refused. Nothing is saved, so asking again and again does not make the wait longer.
	return { 0, math.ceil((window - credit) / limit) }
end

redis.call('HSET', KEYS[1], 'credit', credit - window, 'at', now)
-- After one window without requests the bucket is full again, which is the same as having no key.
redis.call('PEXPIRE', KEYS[1], window)
return { 1, 0 }
