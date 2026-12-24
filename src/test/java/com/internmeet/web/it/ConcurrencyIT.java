package com.internmeet.web.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.internmeet.web.user.Role;

/**
 * Aynı anda gelen isteklerde iş kurallarının korunması.
 * Tüm istekler aynı anda başlatılır; sonuçta kural yine de sağlanmalıdır.
 */
@DisplayName("Eşzamanlı isteklerde iş kuralları")
class ConcurrencyIT extends IntegrationTestBase {

    static final String COMPANY = "firma@test.com";
    static final String CAREER = "kariyer@test.com";
    static final int PARALLEL = 6;

    @Test
    @DisplayName("Kural 3 - aynı anda gelen kabullerde kontenjan aşılmaz")
    void esZamanliKabullerKontenjaniAsmaz() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 2);
        List<Long> applicationIds = new ArrayList<>();
        for (int i = 0; i < PARALLEL; i++) {
            String student = "ogrenci" + i + "@test.com";
            studentWithCompleteCv(student);
            long applicationId = id(apply(student, listingId));
            moveToInterview(COMPANY, applicationId);
            applicationIds.add(applicationId);
        }

        List<Integer> statuses = runConcurrently(applicationIds.stream()
                .<Callable<Integer>>map(id -> () -> changeStatus(COMPANY, id, "ACCEPTED")
                        .andReturn().getResponse().getStatus())
                .toList());

        assertThat(statuses).filteredOn(s -> s == 200).hasSize(2);
        assertThat(statuses).filteredOn(s -> s == 422).hasSize(PARALLEL - 2);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM applications WHERE listing_id = ? AND status = 'ACCEPTED'", Long.class, listingId))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("Kural 4 - aynı öğrencinin aynı anda gönderdiği başvurulardan yalnızca biri kaydedilir")
    void esZamanliAyniBasvurulardanBiriKaydedilir() throws Exception {
        createPrivileged(CAREER, Role.CAREER_CENTER);
        long listingId = approvedCompanyWithPublishedListing(COMPANY, CAREER, 5);
        studentWithCompleteCv("ayse@test.com");

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < PARALLEL; i++) {
            tasks.add(() -> apply("ayse@test.com", listingId).andReturn().getResponse().getStatus());
        }
        List<Integer> statuses = runConcurrently(tasks);

        assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(PARALLEL - 1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM applications", Long.class)).isEqualTo(1);
    }

    /** Görevleri ayrı thread'lerde, bir başlangıç işaretiyle aynı anda çalıştırır. */
    private static List<Integer> runConcurrently(List<Callable<Integer>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
