local cur = tonumber(redis.call('GET', KEYS[1]))
local target = tonumber(ARGV[1])
if not cur or not target then
    return 0
end
if cur > target then
    redis.call('SET', KEYS[1], ARGV[1])
    return 1
end
return 0