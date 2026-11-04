package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatSettings;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import static org.springframework.data.mongodb.core.query.Criteria.where;

@Service
@RequiredArgsConstructor
public class ChatSettingsService {
    private final MongoTemplate mongo;
    private final ChatAccessPolicy access;
    private final ChatWorkingHoursPolicy hours;
    public ChatSettings load() {
        ChatSettings settings=mongo.findById("default",ChatSettings.class);
        if(settings!=null) return settings;
        try { return mongo.insert(new ChatSettings()); }
        catch(org.springframework.dao.DuplicateKeyException e) { return mongo.findById("default",ChatSettings.class); }
    }
    public SettingsResponse detail() { access.view(); return SettingsResponse.from(load()); }
    public InfoResponse info() {
        access.student(); ChatSettings s=load(); Instant now=Instant.now();
        return new InfoResponse(s.getGreeting(),s.getEmergencyHotline(),s.getEmergencyNote(),hours.isOpen(s,now),
                hours.nextOpen(s,now),s.getTimezone(),s.getWorkingHours());
    }
    public SettingsResponse save(SettingsRequest r) {
        var actor=access.admin();
        try { ZoneId.of(r.timezone()); } catch(DateTimeException e) { throw bad("Múi giờ không hợp lệ"); }
        if(r.workingHours()==null || r.workingHours().isEmpty()) throw bad("Cần ít nhất một ca làm việc");
        var sorted=r.workingHours().stream().sorted(Comparator.comparingInt(WorkingHourRequest::dayOfWeek).thenComparing(WorkingHourRequest::start)).toList();
        WorkingHourRequest previous=null;
        for(var h:sorted) {
            if(h.start()==null || h.end()==null || !h.end().isAfter(h.start()) || h.dayOfWeek()<1 || h.dayOfWeek()>7) throw bad("Ca làm việc không hợp lệ");
            if(previous!=null && previous.dayOfWeek()==h.dayOfWeek() && h.start().isBefore(previous.end())) throw bad("Ca làm việc bị trùng");
            previous=h;
        }
        ChatSettings s=new ChatSettings();
        s.setWorkingHours(sorted.stream().map(h -> new ChatSettings.WorkingHour(h.dayOfWeek(),h.start(),h.end())).toList());
        s.setTimezone(r.timezone()); s.setGreeting(r.greeting().trim()); s.setOffHoursMessage(r.offHoursMessage().trim());
        s.setEmergencyHotline(r.emergencyHotline()==null?"":r.emergencyHotline().trim()); s.setEmergencyNote(r.emergencyNote().trim());
        s.setSlowResponseMinutes(r.slowResponseMinutes()); s.setAutoCloseHours(r.autoCloseHours());
        s.setUpdatedById(actor.getId()); s.setUpdatedAt(Instant.now()); return SettingsResponse.from(mongo.save(s));
    }
    private ApiException bad(String message) { return new ApiException(HttpStatus.BAD_REQUEST,message); }
}
