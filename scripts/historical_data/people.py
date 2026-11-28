"""Sinh hồ sơ sinh viên mới (tài khoản, hồ sơ, người liên hệ khẩn cấp) cho từng khóa."""
from __future__ import annotations

import random
import unicodedata
from datetime import date, datetime, timedelta

from domain import VN, IdFactory, Student

LAST_NAMES = ["Nguyễn", "Trần", "Lê", "Phạm", "Hoàng", "Huỳnh", "Phan", "Vũ", "Võ", "Đặng", "Bùi", "Đỗ", "Hồ",
              "Ngô", "Dương", "Lý", "Đinh", "Trương", "Lâm", "Mai", "Tô", "Châu", "Thái", "Quách"]
MALE_MIDDLE = ["Văn", "Minh", "Quốc", "Đức", "Hoàng", "Thanh", "Gia", "Tuấn", "Hữu", "Công", "Nhật", "Anh", "Trọng"]
FEMALE_MIDDLE = ["Thị", "Ngọc", "Thu", "Thanh", "Phương", "Khánh", "Bảo", "Minh", "Mỹ", "Hoài", "Diệu", "Như"]
MALE_GIVEN = ["An", "Bình", "Cường", "Dũng", "Duy", "Đạt", "Hải", "Hiếu", "Hoàng", "Huy", "Khang", "Khoa", "Kiên",
              "Long", "Lộc", "Minh", "Nam", "Nghĩa", "Nhân", "Phát", "Phong", "Phúc", "Quân", "Sơn", "Tài",
              "Thắng", "Thành", "Thiện", "Tín", "Toàn", "Trí", "Trung", "Tuấn", "Việt", "Vinh", "Vũ"]
FEMALE_GIVEN = ["Anh", "Châu", "Chi", "Diễm", "Dung", "Giang", "Hà", "Hân", "Hạnh", "Hiền", "Hoa", "Hương", "Lan",
                "Linh", "Ly", "Mai", "My", "Nga", "Ngân", "Nhi", "Như", "Oanh", "Phương", "Quyên", "Quỳnh",
                "Tâm", "Thảo", "Thư", "Trâm", "Trang", "Trinh", "Uyên", "Vân", "Vy", "Xuân", "Yến"]
PROVINCES = [("Bình Định", "052"), ("Quảng Ngãi", "051"), ("Phú Yên", "054"), ("Khánh Hòa", "056"),
             ("Bình Thuận", "060"), ("Ninh Thuận", "058"), ("Đắk Lắk", "066"), ("Gia Lai", "064"),
             ("Lâm Đồng", "068"), ("Tây Ninh", "072"), ("Long An", "080"), ("Tiền Giang", "082"),
             ("Bến Tre", "083"), ("Vĩnh Long", "086"), ("Đồng Tháp", "087"), ("An Giang", "089"),
             ("Kiên Giang", "091"), ("Cần Thơ", "092"), ("Sóc Trăng", "094"), ("Bạc Liêu", "095"),
             ("Cà Mau", "096"), ("Quảng Nam", "049"), ("Đồng Nai", "075"), ("Bà Rịa - Vũng Tàu", "077")]
STREETS = ["Lê Lợi", "Trần Hưng Đạo", "Nguyễn Huệ", "Hùng Vương", "Quang Trung", "Lý Thường Kiệt", "Nguyễn Trãi",
           "Phan Chu Trinh", "Hai Bà Trưng", "Lê Duẩn", "Ngô Quyền", "Võ Thị Sáu", "Nguyễn Văn Linh"]
PROGRAMS = [
    ("Công nghệ thông tin", "Công nghệ thông tin", "Kỹ thuật phần mềm", "DHKTPM"),
    ("Công nghệ thông tin", "Công nghệ thông tin", "Hệ thống thông tin", "DHHTTT"),
    ("Công nghệ thông tin", "Công nghệ thông tin", "Mạng máy tính và truyền thông dữ liệu", "DHMMT"),
    ("Kỹ thuật điện", "Kỹ thuật điện", "Hệ thống điện", "DHDK"),
    ("Kỹ thuật điện", "Kỹ thuật điện", "Điện công nghiệp", "DHDK"),
    ("Điện tử - Viễn thông", "Điện tử - Viễn thông", "Kỹ thuật điện tử - viễn thông", "DHDTVT"),
    ("Cơ khí", "Cơ khí", "Cơ điện tử", "DHCK"),
    ("Cơ khí", "Cơ khí", "Công nghệ chế tạo máy", "DHCK"),
    ("Kinh tế", "Kinh tế", "Quản trị kinh doanh", "DHKD"),
    ("Kinh tế", "Kinh tế", "Kế toán", "DHKD"),
    ("Kinh tế", "Kinh tế", "Tài chính - Ngân hàng", "DHKD"),
    ("Ngôn ngữ Anh", "Ngôn ngữ Anh", "Tiếng Anh thương mại", "DHNNA"),
]
BANKS = [("Vietcombank", "Chi nhánh Tân Bình"), ("BIDV", "Chi nhánh Gia Định"), ("Agribank", "Chi nhánh Trung tâm Sài Gòn"),
         ("VietinBank", "Chi nhánh 7"), ("MB Bank", "Chi nhánh Bắc Sài Gòn"), ("Techcombank", "Chi nhánh Phú Nhuận")]
PHONE_PREFIXES = ["032", "033", "034", "035", "036", "037", "038", "039", "070", "076", "077", "078", "079", "081",
                  "082", "083", "084", "085", "086", "088", "089", "090", "091", "093", "094", "096", "097", "098"]


class PeopleFactory:
    """Tạo sinh viên mới: mã = 2 số cuối năm nhập học + 6 số thứ tự, tài khoản đăng nhập = mã sinh viên."""

    def __init__(self, rng: random.Random, ids: IdFactory, taken_codes: set[str], taken_usernames: set[str]):
        self.rng = rng
        self.ids = ids
        self.taken_codes = taken_codes
        self.taken_usernames = taken_usernames
        self.phones: set[str] = set()

    def cohort(self, entry_year: int, count: int, first_sequence: int = 201) -> list[Student]:
        students: list[Student] = []
        sequence = first_sequence
        while len(students) < count:
            code = f"{entry_year % 100:02d}{sequence:06d}"
            sequence += 1
            if code in self.taken_codes or code in self.taken_usernames:
                continue
            self.taken_codes.add(code)
            students.append(self._student(entry_year, code))
        return students

    def _student(self, entry_year: int, code: str) -> Student:
        rng = self.rng
        gender = "male" if rng.random() < 0.5 else "female"
        last = rng.choice(LAST_NAMES)
        middle = rng.choice(MALE_MIDDLE if gender == "male" else FEMALE_MIDDLE)
        given = rng.choice(MALE_GIVEN if gender == "male" else FEMALE_GIVEN)
        full_name = f"{last} {middle} {given}"
        province, _ = rng.choice(PROVINCES)
        faculty, major, specialization, prefix = rng.choice(PROGRAMS)
        yy = entry_year % 100
        birth = date(entry_year - 18, rng.randint(1, 12), rng.randint(1, 28))
        created = datetime(entry_year, 7, rng.randint(20, 31), rng.randint(8, 20), rng.randint(0, 59), tzinfo=VN)
        return Student(
            id=self.ids.uuid("student", code),
            code=code,
            username=code,
            full_name=full_name,
            gender=gender,
            cohort=f"{entry_year}-{entry_year + 1}",
            entry_year=entry_year,
            email=f"{self._slug(full_name)}.{code}@example.edu.vn",
            phone=self._phone(),
            birth_date=birth,
            address=f"{rng.randint(1, 450)} {rng.choice(STREETS)}, {province}",
            hometown=province,
            faculty=faculty,
            major=major,
            specialization=specialization,
            class_name=f"{prefix}{yy:02d}{rng.choice('ABCD')}",
            created_at=created,
            enrollment_date=date(entry_year, 8, rng.randint(1, 20)),
        )

    def contacts(self, student: Student) -> list[dict]:
        rng = self.rng
        last = student.full_name.split()[0]
        father = f"{last} {rng.choice(MALE_MIDDLE)} {rng.choice(MALE_GIVEN)}"
        mother = f"{rng.choice(LAST_NAMES)} {rng.choice(FEMALE_MIDDLE)} {rng.choice(FEMALE_GIVEN)}"
        moment = student.created_at
        return [
            dict(id=self.ids.uuid("contact", student.code, 1), student_id=student.id, full_name=father,
                 relationship="Bố", phone=self._phone(), address=student.address, created_at=moment, updated_at=moment),
            dict(id=self.ids.uuid("contact", student.code, 2), student_id=student.id, full_name=mother,
                 relationship="Mẹ", phone=self._phone(), address=student.address, created_at=moment, updated_at=moment),
        ]

    def profile(self, student: Student) -> dict:
        """Các cột hồ sơ không đổi theo thời gian của bảng students."""
        rng = self.rng
        bank, branch = rng.choice(BANKS)
        province_code = next(code for name, code in PROVINCES if name == student.hometown)
        century_gender = ("2" if student.gender == "male" else "3")
        cccd = f"{province_code}{century_gender}{student.birth_date.year % 100:02d}{rng.randint(0, 999999):06d}"
        issue = date(student.entry_year - rng.randint(0, 2), rng.randint(1, 12), rng.randint(1, 28))
        return dict(
            course=student.cohort,
            course_period=f"{student.entry_year} - {student.entry_year + 4}",
            current_academic_year="2026 - 2027",
            enrollment_date=student.enrollment_date,
            class_name=student.class_name,
            faculty=student.faculty,
            major=student.major,
            specialization=student.specialization,
            education_level="Đại học",
            education_system="Chính quy",
            ethnicity="Kinh" if rng.random() < 0.92 else rng.choice(["Hoa", "Khmer", "Chăm", "Tày"]),
            nationality="Việt Nam",
            region=rng.choice(["Khu vực 1", "Khu vực 2", "Khu vực 2 - Nông thôn", "Khu vực 3"]),
            religion="Không" if rng.random() < 0.8 else rng.choice(["Phật giáo", "Công giáo", "Cao Đài"]),
            policy_category="Không",
            place_of_birth=student.hometown,
            cccd=cccd,
            document_type="Căn cước công dân",
            document_issue_date=issue,
            document_expiry_date=date(issue.year + 10, issue.month, issue.day),
            document_issued_by="Cục CSQLHC về TTXH",
            account_number=f"1903{student.code}",
            account_holder=student.full_name,
            bank_name=bank,
            bank_branch=branch,
            campus="Cơ sở 1 (Thành phố Hồ Chí Minh)",
            university="Trường Đại học Công nghệ Thông tin",
            contact_address=student.address,
        )

    def _phone(self) -> str:
        while True:
            phone = self.rng.choice(PHONE_PREFIXES) + f"{self.rng.randint(0, 9_999_999):07d}"
            if phone not in self.phones:
                self.phones.add(phone)
                return phone

    @staticmethod
    def _slug(name: str) -> str:
        text = unicodedata.normalize("NFD", name.replace("Đ", "D").replace("đ", "d"))
        text = "".join(ch for ch in text if unicodedata.category(ch) != "Mn")
        return ".".join(part.lower() for part in text.split())
