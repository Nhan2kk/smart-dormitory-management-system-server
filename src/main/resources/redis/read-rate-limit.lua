-- One key per authenticated user, HTTP method and logical API (aliases share the same key).
-- All admission operations are atomic; only admitted requests are recorded.
local limit = tonumber(ARGV[1])
local window_ms = tonumber(ARGV[2])
local time = redis.call('TIME')
local now_us = tonumber(time[1]) * 1000000 + tonumber(time[2])
local window_us = window_ms * 1000

redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now_us - window_us)
if redis.call('ZCARD', KEYS[1]) >= limit then
    local oldest = redis.call('ZRANGE', KEYS[1], 0, 0, 'WITHSCORES')
    return math.max(1, math.ceil((tonumber(oldest[2]) + window_us - now_us) / 1000))
end

redis.call('ZADD', KEYS[1], now_us, ARGV[3])
-- Round expiry up so millisecond TTL resolution never expires the key before the window ends.
redis.call('PEXPIREAT', KEYS[1], math.ceil((now_us + window_us) / 1000))
return 0
