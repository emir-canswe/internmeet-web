# InternMeet Web – Yol Haritası

Hocanın istediği pipeline'ı aşama aşama kuruyoruz. Her aşama bir veya birkaç küçük commit'tir.
Bir aşama bittiğinde pipeline'daki ilgili job gerçek işi yapmaya başlar.

```
Code Commit → Unit Test → Integration Test → E2E Test → AI Agent Test → Deploy
```

| Aşama | Ne yapılır | Pipeline job'u | Durum |
|---|---|---|---|
| **0. İskelet ve pipeline** | Spring Boot projesi, Maven Wrapper, GitHub Actions'ta 6 aşamalı ve birbirine bağlı (`needs`) workflow | Tümü (sonraki aşamalar yer tutucu) | ✅ |
| **1. Alan modeli ve iş kuralları** | Kullanıcı, rol, şirket, ilan, CV, başvuru; README §3.2'deki 8 iş kuralı servis katmanında | – | ✅ |
| **2. Unit Test** | JUnit 5 + Mockito ile iş kurallarının birim testleri (kontenjan, durum geçişleri, tek başvuru, son tarih, CV doluluğu) | `unit-test` | ✅ |
| **3. Veritabanı ve API** | PostgreSQL + Spring Data JPA, REST uç noktaları, Spring Security ile rol bazlı yetki | – | ⏳ |
| **4. Integration Test** | Spring Boot Test + MockMvc + Testcontainers (gerçek PostgreSQL); API → servis → veritabanı akışı, yetkisiz istekler | `integration-test` | ⏳ |
| **5. Web arayüzü** | Thymeleaf ekranları: kayıt/giriş, CV, ilan listesi, başvuru, şirket paneli, kariyer merkezi onayı | – | ⏳ |
| **6. E2E Test** | Selenium WebDriver (headless Chrome): öğrenci ve şirket senaryoları baştan sona; hata anında ekran görüntüsü | `e2e-test` | ⏳ |
| **7. AI Agent Test** | LLM tabanlı test ajanı: gereksinimlerden senaryo üretir, eksik testleri bulur, senaryoları çalışan uygulamada dener, logları analiz edip rapor yazar | `ai-agent-test` | ⏳ |
| **8. Deploy** | Docker imajı, barındırma servisine otomatik deploy, deploy sonrası sağlık kontrolü (`/actuator/health`) | `deploy` | ⏳ |

## İş kurallarının koddaki yeri

Kural ihlallerinde `DomainException` fırlatılır; hangi kuralın ihlal edildiği `ErrorCode` ile belirtilir
(`ErrorCode.rule()` README §3.2'deki kural numarasını verir).

| # | İş kuralı | Uygulandığı yer | ErrorCode |
|---|---|---|---|
| 1 | Kayıtta yalnızca öğrenci/şirket; kullanıcı kendi rolünü değiştiremez | `UserService.register`, `UserService.changeRole` | `ROLE_NOT_ALLOWED_AT_REGISTRATION`, `ROLE_CHANGE_FORBIDDEN` |
| 2 | Onaysız şirket ilan yayınlayamaz | `InternshipListing.publish`, `CompanyService.approve` | `COMPANY_NOT_APPROVED` |
| 3 | Kabul sayısı kontenjanı aşamaz | `ApplicationService.changeStatus`, `ApplicationService.apply` | `QUOTA_FULL` |
| 4 | Aynı ilana tek başvuru | `ApplicationService.apply` | `DUPLICATE_APPLICATION` |
| 5 | CV zorunlu alanları dolu olmalı | `Cv.missingRequiredFields`, `ApplicationService.apply` | `CV_INCOMPLETE` |
| 6 | Son tarihi geçen ilana başvurulamaz | `InternshipListing.isDeadlinePassed`, `ApplicationService.apply` | `DEADLINE_PASSED`, `LISTING_NOT_OPEN` |
| 7 | Sabit durum geçişleri, öğrenci geri çekebilir | `ApplicationStatus.allowedNext`, `Application.moveTo`, `Application.withdraw` | `INVALID_STATUS_TRANSITION` |
| 8 | Şirket yalnızca kendi ilanının başvurularını görür | `ApplicationService.listForListing`, `ApplicationService.changeStatus` | `NOT_LISTING_OWNER` |

Notlar:
- Durum geçişleri README'deki gibi katıdır: `PENDING → IN_REVIEW → INTERVIEW → ACCEPTED / REJECTED`. Şirket bir adım atlayamaz.
- Kariyer merkezi ve admin, denetim amacıyla tüm ilanların başvurularını görebilir.
- Zamana bağlı kurallar `Clock` üzerinden çalışır; testlerde sabit tarih verilebilir.
- Aşama 3'e kadar veriler bellekte (`InMemory*Repository`) tutulur. Repository arayüzleri Spring Data isimlendirmesiyle yazıldı, JPA'ya geçiş için hazır.

## Birim testleri (Aşama 2)

8 iş kuralının her biri hem "izin verilen" hem "reddedilen" durumlarıyla test edilir.
Servis testlerinde bağımlılıklar Mockito ile taklit edilir, zaman `Clock.fixed` ile sabitlenir.

| Test sınıfı | Kapsadığı kurallar |
|---|---|
| `UserServiceTest` | 1: kayıtta izinli roller, rol değiştirme yetkisi; e-posta/şifre doğrulama |
| `CompanyServiceTest` | 2: şirketi yalnızca kariyer merkezi onaylar/reddeder |
| `CvTest` | 5: her zorunlu alanın tek tek eksik olduğu durumlar |
| `InternshipListingTest` | 2: onaysız/reddedilmiş şirket yayınlayamaz; 6: son tarih sınırı (gün dahil) |
| `ListingServiceTest` | 2, 6: ilan oluşturma doğrulamaları ve yayınlama |
| `ApplicationStatusTest` | 7: tüm izinli ve yasak durum geçişleri |
| `ApplicationTest` | 7: geri çekme, adım atlama |
| `ApplicationServiceTest` | 3, 4, 5, 6, 7, 8: başvuru, kabul, geri çekme, görüntüleme |

Pipeline'da `unit-test` job'u şunları üretir:
- GitHub Actions özet sayfasında test sınıfı bazında sonuç tablosu ve satır kapsamı (`scripts/ci/test_summary.py`)
- `unit-test-reports` artifact'ı: Surefire XML raporları + JaCoCo HTML kapsama raporu

## Kurallar
- Testler isimlendirmeye göre ayrılır: `*Test.java` → birim (`./mvnw test`), `*IT.java` → entegrasyon (`./mvnw verify`).
- Herhangi bir job başarısız olursa sonraki job'lar çalışmaz, deploy yapılmaz.
- Deploy yalnızca `main` dalına push'ta çalışır.
- Test raporları her çalıştırmada GitHub Actions artifact'ı olarak saklanır.

## Lokal çalıştırma
```bash
./mvnw spring-boot:run      # uygulama: http://localhost:8080
./mvnw test                 # birim testleri
./mvnw verify               # birim + entegrasyon testleri
```
Windows'ta `./mvnw` yerine `mvnw.cmd` kullanılır.
