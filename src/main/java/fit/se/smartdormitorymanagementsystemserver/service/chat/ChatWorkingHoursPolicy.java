package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatSettings;
import java.time.*;
import java.util.Comparator;
import org.springframework.stereotype.Component;

@Component
public class ChatWorkingHoursPolicy {
    public boolean isOpen(ChatSettings s,Instant now) {
        ZonedDateTime local=now.atZone(ZoneId.of(s.getTimezone()));
        return s.getWorkingHours().stream().anyMatch(h -> h.dayOfWeek()==local.getDayOfWeek().getValue()
                && !local.toLocalTime().isBefore(h.start()) && local.toLocalTime().isBefore(h.end()));
    }
    public Instant nextOpen(ChatSettings s,Instant now) {
        if(isOpen(s,now)) return now;
        ZonedDateTime local=now.atZone(ZoneId.of(s.getTimezone()));
        for(int i=0;i<=7;i++) {
            LocalDate date=local.toLocalDate().plusDays(i);
            var next=s.getWorkingHours().stream().filter(h -> h.dayOfWeek()==date.getDayOfWeek().getValue())
                    .map(h -> date.atTime(h.start()).atZone(local.getZone()).toInstant()).filter(t -> t.isAfter(now))
                    .min(Comparator.naturalOrder());
            if(next.isPresent()) return next.get();
        }
        throw new IllegalStateException("Chat working hours are empty");
    }
    /** An open shift since the last notice starts a new off-hours interval. */
    public boolean needsNotice(ChatSettings s,Instant previous,Instant now) {
        return !isOpen(s,now) && (previous==null || !nextOpen(s,previous).isAfter(now));
    }
    public long workingMinutes(ChatSettings s,Instant from,Instant to) {
        long minutes=0;
        ZoneId zone=ZoneId.of(s.getTimezone());
        for(LocalDate date=from.atZone(zone).toLocalDate();!date.isAfter(to.atZone(zone).toLocalDate());date=date.plusDays(1)) {
            for(var h:s.getWorkingHours()) if(h.dayOfWeek()==date.getDayOfWeek().getValue()) {
                Instant start=date.atTime(h.start()).atZone(zone).toInstant(), end=date.atTime(h.end()).atZone(zone).toInstant();
                Instant a=start.isBefore(from)?from:start,b=end.isAfter(to)?to:end;
                if(b.isAfter(a)) minutes+=Duration.between(a,b).toMinutes();
            }
        }
        return minutes;
    }
}
