FROM fluentd:v1.19.4-debian-1.0
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends build-essential \
    && gem install fluent-plugin-mongo --version 1.6.3 --no-document \
    && apt-get purge -y --auto-remove build-essential \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p /fluentd/buffer \
    && chown -R fluent:fluent /fluentd/buffer
COPY fluent.conf /fluentd/etc/fluent.conf
COPY filter_sdms_redis.rb /fluentd/plugins/filter_sdms_redis.rb
USER fluent
CMD ["fluentd", "-c", "/fluentd/etc/fluent.conf", "-p", "/fluentd/plugins", "--suppress-config-dump"]
