-- Runs inside Redis as one step: no other command can run in between.
--
-- KEYS[1]  the key to limit
-- ARGV     the numbers you decide to pass, for example limit and window in milliseconds
--
-- TODO 1: Get the current time. From the caller, or from Redis with redis.call('TIME')? Think about
--         several servers whose clocks disagree.
-- TODO 2: Read the state of this key. It may not exist yet.
-- TODO 3: Work out the new state: refill the bucket, or drop requests that left the window.
-- TODO 4: Decide. If allowed, save the new state. Should a refused request change it?
-- TODO 5: Set an expiry, so keys of visitors who never return do not stay forever.
-- TODO 6: Return whether it is allowed and, if not, how many milliseconds to wait.
--         Careful: Redis cuts Lua numbers down to whole numbers when returning them.

return redis.error_reply('rate_limiter.lua is not written yet')
