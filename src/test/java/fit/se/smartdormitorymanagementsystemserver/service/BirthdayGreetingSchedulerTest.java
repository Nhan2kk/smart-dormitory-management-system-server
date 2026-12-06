package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import org.junit.jupiter.api.Test;

class BirthdayGreetingSchedulerTest {

    @Test
    void contentAddressesTheUserByName() {
        User user = new User();
        user.setFullName("Nguyễn Văn A");
        assertTrue(BirthdayGreetingScheduler.content(user).contains("Nguyễn Văn A"));
    }
}
