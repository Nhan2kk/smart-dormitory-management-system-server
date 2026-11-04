package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import lombok.RequiredArgsConstructor;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ChatParticipantResolver {
    private final UserRepository users;
    private final StudentRepository students;
    private final EmployeeRepository employees;
    private final BuildingRepository buildings;
    private final ResidencyRecordService residency;
    private final ChatAccessPolicy access;
    /** Resolve live instead of caching: revocation and account locks take effect immediately. */
    @Transactional(readOnly=true)
    public List<User> staff() {
        return users.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN,UserRole.EMPLOYEE)).stream().filter(access::canView).toList();
    }
    public Optional<User> student(String id) { return users.findById(id).filter(access::active); }
    @Transactional(readOnly=true)
    public Set<String> myBuildingIds(User user) {
        return employees.findById(user.getId()).map(e -> e.getBuildings().stream().map(Building::getId)
                .collect(java.util.stream.Collectors.toSet())).orElse(Set.of());
    }
    @Transactional(readOnly=true)
    public void refreshStudent(ChatConversation c) {
        Student student=students.findById(c.getStudentId()).orElseThrow();
        c.setStudentName(student.getFullName()); c.setStudentCode(student.getStudentCode());
        c.setBuildingId(null); c.setBuildingName(null); c.setRoomCode(null);
        residency.findCurrent(student.getId()).map(ResidencyRecord::getRoom).ifPresent(room -> {
            c.setRoomCode(room.getCode());
            if(room.getBuilding()!=null) { c.setBuildingId(room.getBuilding().getId()); c.setBuildingName(room.getBuilding().getName()); }
        });
    }
    public Optional<User> eligibleAssignee(String id) { return users.findById(id).filter(access::canReply); }
    @Transactional(readOnly=true)
    public java.util.List<fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.BuildingResponse> buildings() {
        access.view();
        return buildings.findAll(org.springframework.data.domain.Sort.by("name")).stream()
                .map(b -> new fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.BuildingResponse(b.getId(),b.getName())).toList();
    }
}
