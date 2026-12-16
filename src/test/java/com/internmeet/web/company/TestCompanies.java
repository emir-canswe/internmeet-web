package com.internmeet.web.company;

public final class TestCompanies {

    private TestCompanies() {
    }

    public static Company pending(long id, long ownerId) {
        Company company = new Company(ownerId, "Şirket " + id, "İstanbul", "Açıklama");
        company.setId(id);
        return company;
    }

    public static Company approved(long id, long ownerId) {
        Company company = pending(id, ownerId);
        company.approve();
        return company;
    }

    public static Company rejected(long id, long ownerId) {
        Company company = pending(id, ownerId);
        company.reject("Eksik belge");
        return company;
    }
}
