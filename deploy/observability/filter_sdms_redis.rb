require 'fluent/plugin/filter'

module Fluent::Plugin
  class SdmsRedisFilter < Filter
    Fluent::Plugin.register_filter('sdms_redis', self)

    def filter(tag, time, record)
      message = record.fetch('log', '').to_s.encode('UTF-8', invalid: :replace, undef: :replace)[0, 8192]
      message = message.gsub(/(mongodb(?:\+srv)?|rediss?):\/\/[^\s<>]+/i, '\1://[redacted]')
      message = message.gsub(/Bearer\s+[^\s,;]+/i, 'Bearer [redacted]')
      message = message.gsub(/((?:password|passwd|token|secret|authorization|api[_-]?key)\s*[=:]\s*)(?:"[^"]*"|'[^']*'|[^\s,;]+)/i, '\1[redacted]')
      message = message.gsub(/[\x00-\x08\x0b-\x1f\x7f]/, '')[0, 4000]
      marker = message.match(/\A\d+:[A-Z]\s+\d{1,2}\s+[A-Za-z]{3}\s+\d{4}\s+\d{2}:\d{2}:\d{2}\.\d+\s+([.*#-])\s/)
      level = marker ? {'.' => 'DEBUG', '-' => 'DEBUG', '*' => 'INFO', '#' => 'WARN'}[marker[1]] : 'UNKNOWN'
      level = 'ERROR' if message.match?(/\b(fatal|panic|error|failed|denied)\b/i)
      days = Integer(ENV.fetch('OBSERVABILITY_RETENTION_DAYS', '7')).clamp(1, 30)
      {
        'environment' => (ENV['OBSERVABILITY_ENVIRONMENT'].to_s.empty? ? ENV.fetch('OBSERVABILITY_DEFAULT_ENVIRONMENT', 'prod') : ENV['OBSERVABILITY_ENVIRONMENT'])[0, 100],
        'instance' => record.fetch('container_name', 'redis').to_s.delete_prefix('/')[0, 100],
        'level' => level,
        'source' => record.fetch('source', 'stdout').to_s[0, 20],
        'message' => message,
        'expiresAt' => time.to_i + days * 86_400
      }
    end
  end
end
