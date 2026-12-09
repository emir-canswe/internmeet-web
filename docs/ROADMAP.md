# InternMeet Web – Yol Haritası

Hocanın istediği pipeline'ı aşama aşama kuruyoruz. Her aşama bir veya birkaç küçük commit'tir.
Bir aşama bittiğinde pipeline'daki ilgili job gerçek işi yapmaya başlar.

```
Code Commit → Unit Test → Integration Test → E2E Test → AI Agent Test → Deploy
```

| Aşama | Ne yapılır | Pipeline job'u | Durum |
|---|---|---|---|
| **0. İskelet ve pipeline** | Spring Boot projesi, Maven Wrapper, GitHub Actions'ta 6 aşamalı ve birbirine bağlı (`needs`) workflow | Tümü (sonraki aşamalar yer tutucu) | ✅ |
| **1. Alan modeli ve iş kuralları** | Kullanıcı, rol, şirket, ilan, CV, başvuru; README §3.2'deki 8 iş kuralı servis katmanında | – | ⏳ |
| **2. Unit Test** | JUnit 5 + Mockito ile iş kurallarının birim testleri (kontenjan, durum geçişleri, tek başvuru, son tarih, CV doluluğu) | `unit-test` | ⏳ |
| **3. Veritabanı ve API** | PostgreSQL + Spring Data JPA, REST uç noktaları, Spring Security ile rol bazlı yetki | – | ⏳ |
| **4. Integration Test** | Spring Boot Test + MockMvc + Testcontainers (gerçek PostgreSQL); API → servis → veritabanı akışı, yetkisiz istekler | `integration-test` | ⏳ |
| **5. Web arayüzü** | Thymeleaf ekranları: kayıt/giriş, CV, ilan listesi, başvuru, şirket paneli, kariyer merkezi onayı | – | ⏳ |
| **6. E2E Test** | Selenium WebDriver (headless Chrome): öğrenci ve şirket senaryoları baştan sona; hata anında ekran görüntüsü | `e2e-test` | ⏳ |
| **7. AI Agent Test** | LLM tabanlı test ajanı: gereksinimlerden senaryo üretir, eksik testleri bulur, senaryoları çalışan uygulamada dener, logları analiz edip rapor yazar | `ai-agent-test` | ⏳ |
| **8. Deploy** | Docker imajı, barındırma servisine otomatik deploy, deploy sonrası sağlık kontrolü (`/actuator/health`) | `deploy` | ⏳ |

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
