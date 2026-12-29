package com.internmeet.web.cv;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import com.internmeet.web.common.BaseEntity;

@Entity
@Table(name = "cvs")
public class Cv extends BaseEntity {

    private Long studentId;
    private String fullName;
    private String email;
    private String phone;
    private String university;
    private String department;
    private Integer graduationYear;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "cv_skills", joinColumns = @JoinColumn(name = "cv_id"))
    @OrderColumn(name = "position")
    @Column(name = "skill")
    private List<String> skills = new ArrayList<>();
    private String about;

    protected Cv() {
    }

    public Cv(Long studentId) {
        this.studentId = studentId;
    }

    /** Kural 5: başvuru için doldurulması zorunlu alanlardan eksik olanlar. */
    private static final Map<String, String> FIELD_LABELS = Map.of(
            "fullName", "Ad soyad", "email", "E-posta", "phone", "Telefon", "university", "Üniversite",
            "department", "Bölüm", "graduationYear", "Mezuniyet yılı", "skills", "Yetenekler");

    /** Zorunlu alanın ekranda görünen Türkçe adı. */
    public static String fieldLabel(String field) {
        return FIELD_LABELS.getOrDefault(field, field);
    }

    /** Zorunlu alan sayısı (CV doluluk oranı için). */
    public static int requiredFieldCount() {
        return FIELD_LABELS.size();
    }

    public List<String> missingRequiredFields() {
        List<String> missing = new ArrayList<>();
        if (isBlank(fullName)) {
            missing.add("fullName");
        }
        if (isBlank(email)) {
            missing.add("email");
        }
        if (isBlank(phone)) {
            missing.add("phone");
        }
        if (isBlank(university)) {
            missing.add("university");
        }
        if (isBlank(department)) {
            missing.add("department");
        }
        if (graduationYear == null) {
            missing.add("graduationYear");
        }
        if (skills == null || skills.stream().allMatch(Cv::isBlank)) {
            missing.add("skills");
        }
        return missing;
    }

    public boolean isComplete() {
        return missingRequiredFields().isEmpty();
    }

    void update(CvData data) {
        this.fullName = data.fullName();
        this.email = data.email();
        this.phone = data.phone();
        this.university = data.university();
        this.department = data.department();
        this.graduationYear = data.graduationYear();
        this.skills = data.skills() == null ? new ArrayList<>() : new ArrayList<>(data.skills());
        this.about = data.about();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public Long getStudentId() {
        return studentId;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getUniversity() {
        return university;
    }

    public String getDepartment() {
        return department;
    }

    public Integer getGraduationYear() {
        return graduationYear;
    }

    public List<String> getSkills() {
        return List.copyOf(skills);
    }

    public String getAbout() {
        return about;
    }
}
