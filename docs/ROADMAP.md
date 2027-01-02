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
| **3. Veritabanı ve API** | PostgreSQL + Spring Data JPA, REST uç noktaları, Spring Security ile rol bazlı yetki | – | ✅ |
| **4. Integration Test** | Spring Boot Test + MockMvc + Testcontainers (gerçek PostgreSQL); API → servis → veritabanı akışı, yetkisiz istekler | `integration-test` | ✅ |
| **5. Web arayüzü** | Thymeleaf ekranları: kayıt/giriş, CV, ilan listesi, başvuru, şirket paneli, kariyer merkezi onayı | – | ✅ |
| **6. E2E Test** | Selenium WebDriver (headless Chrome): öğrenci ve şirket senaryoları baştan sona; hata anında ekran görüntüsü | `e2e-test` | ✅ |
| **7. AI Agent Test** | LLM tabanlı test ajanı: gereksinimlerden senaryo üretir, eksik testleri bulur, senaryoları çalışan uygulamada dener, logları analiz edip rapor yazar | `ai-agent-test` | ✅ |
| **8. Deploy** | Docker imajı, otomatik deploy (veritabanı bizim tarafımızda), deploy sonrası sağlık kontrolü (`/actuator/health`) ve duman testi | `deploy` | ✅ |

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

## Birim testleri (Aşama 2)

8 iş kuralının her biri hem "izin verilen" hem "reddedilen" durumlarıyla test edilir.
Servis testlerinde bağımlılıklar Mockito ile taklit edilir, zaman `Clock.fixed` ile sabitlenir.

| Test sınıfı | Kapsadığı kurallar |
|---|---|
| `UserServiceTest` | 1: kayıtta izinli roller, rol değiştirme yetkisi; e-posta/şifre doğrulama |
| `BootstrapAccountsTest` | 1: admin ve kariyer merkezi hesaplarının açılışta oluşturulması, tekrar oluşturulmaması |
| `CvServiceTest` | 5: CV'nin oluşturulması/güncellenmesi, yalnızca öğrencinin kaydedebilmesi |
| `CompanyServiceTest` | 2: şirketi yalnızca kariyer merkezi onaylar/reddeder |
| `CvTest` | 5: her zorunlu alanın tek tek eksik olduğu durumlar |
| `InternshipListingTest` | 2: onaysız/reddedilmiş şirket yayınlayamaz; 6: son tarih sınırı (gün dahil) |
| `ListingServiceTest` | 2, 6: ilan oluşturma doğrulamaları ve yayınlama |
| `ListingFilterTest`, `ListingSearchTest` | İlan arama: kelime, şehir (Türkçe I/İ farkı gözetilmez), son tarihi geçenleri gizleme, sıralama |
| `ApplicationStatusTest` | 7: tüm izinli ve yasak durum geçişleri |
| `ApplicationTest` | 7: geri çekme, adım atlama |
| `ApplicationServiceTest` | 3, 4, 5, 6, 7, 8: başvuru, kabul, geri çekme, görüntüleme |

**Kalite kapısı:** İş kurallarının bulunduğu paketlerde (`application`, `company`, `cv`, `listing`, `user`, `common`)
birim test kapsamı satırda %85, dalda %75'in altına düşerse `unit-test` job'u başarısız olur ve pipeline durur
(`jacoco:check`). Controller, güvenlik ve arayüz kodu entegrasyon ve E2E testleriyle sınanır; onların kapsamı
`target/site/jacoco-it/` raporunda görünür. Şu anki değerler: satır %90,2, dal %88,7.

Pipeline'da `unit-test` job'u şunları üretir:
- GitHub Actions özet sayfasında test sınıfı bazında sonuç tablosu ve satır kapsamı (`scripts/ci/test_summary.py`)
- `unit-test-reports` artifact'ı: Surefire XML raporları + JaCoCo HTML kapsama raporu

## Veritabanı ve API (Aşama 3)

**Veritabanı nerede?** Veriler yalnızca bizim tarafımızda durur:
- Lokal geliştirme: `compose.yaml` ile kendi bilgisayarımızdaki Docker'da PostgreSQL (`internmeet-db` volume'ü).
- Testler: Testcontainers her test çalıştırmasında geçici, boş bir PostgreSQL açar ve sonra siler (lokalde ve CI'da).
- Repoda yalnızca şema (`db/migration`) bulunur; veri ve gerçek şifreler repoya girmez
  (`application-local.properties` git'e eklenmez, örneği `.example` dosyasındadır).

Şema Flyway ile yönetilir, Hibernate yalnızca doğrular (`ddl-auto=validate`). Bazı kurallar veritabanında da korunur:
`uk_applications_listing_student` (Kural 4), `ck_listings_quota`. Kural 3 için kabul ve başvuru sırasında ilan satırı
kilitlenir (`PESSIMISTIC_WRITE`), böylece eşzamanlı kabuller kontenjanı aşamaz.

**Kimlik doğrulama:** API'de HTTP Basic; web arayüzünde form girişi (Aşama 5). Admin ve kariyer merkezi hesapları
kayıtla açılamaz; uygulama açılışta `BOOTSTRAP_*` ortam değişkenlerinden oluşturur.

| Yol | Erişim | Açıklama |
|---|---|---|
| `POST /api/auth/register` | herkes | Öğrenci/şirket kaydı |
| `GET /api/listings`, `GET /api/listings/{id}` | herkes | Yayındaki ilanlar; filtreler: `?q=kelime&city=İzmir&openOnly=true` |
| `GET /api/me` | giriş yapmış | Oturum bilgisi |
| `GET/PUT /api/student/cv` | öğrenci | CV (yanıtta `complete`, `missingFields`) |
| `POST/GET /api/student/applications`, `POST /api/student/applications/{id}/withdraw` | öğrenci | Başvuru, başvurularım, geri çekme |
| `POST/GET /api/company/profile` | şirket | Şirket profili |
| `POST/GET /api/company/listings`, `POST .../{id}/publish`, `POST .../{id}/close` | şirket | İlan yönetimi |
| `GET /api/company/listings/{id}/applications`, `PATCH /api/company/applications/{id}/status` | şirket | Başvuru değerlendirme |
| `GET /api/career-center/companies/pending`, `POST .../{id}/approve`, `POST .../{id}/reject` | kariyer merkezi | Şirket onayı |
| `GET /api/career-center/listings/{id}/applications` | kariyer merkezi | Denetim |
| `PATCH /api/admin/users/{id}/role` | admin | Rol değiştirme |

Hatalar RFC 9457 biçiminde döner; gövdedeki `code` hata kodunu, `rule` README §3.2 kural numarasını verir.
HTTP kodları: 400 geçersiz girdi, 401 giriş yok, 403 yetki yok / başkasının kaydı, 404 yok, 409 çakışma, 422 iş kuralı ihlali.

## Entegrasyon testleri (Aşama 4)

Her test tüm Spring katmanlarıyla ve Testcontainers'ın açtığı gerçek PostgreSQL ile çalışır; istekler MockMvc
üzerinden gerçek HTTP Basic girişiyle (BCrypt) gider. Her test boş veritabanıyla başlar. Sonuçlar hem API yanıtından
hem doğrudan veritabanından doğrulanır.

| Test sınıfı | Kapsam |
|---|---|
| `AuthAndSecurityIT` | Kural 1; kayıt doğrulamaları, şifrenin hash'li saklanması, 401/403, rollerin birbirinin uçlarına erişememesi |
| `CompanyAndListingIT` | Kural 2; onay/red akışı, taslak ve kapalı ilanların görünmemesi, ilan sahipliği, DB kontenjan kısıtı |
| `ApplicationFlowIT` | Kural 3-8; CV'nin kalıcılığı, başvuru, tam durum akışı, kontenjan, son tarih, başka şirket/öğrenci erişimi |
| `ListingSearchIT` | API ve ana sayfada arama/filtreleme; taslak ilanların aramada çıkmaması |
| `ConcurrencyIT` | Aynı anda gelen kabullerde kontenjanın aşılmaması (Kural 3), aynı anda gelen başvurulardan tek kayıt (Kural 4) |

`ConcurrencyIT`'nin gerçekten hata yakaladığı denendi: ilan satır kilidi kaldırıldığında kontenjanı 2 olan ilanda
3, 6 ve 4 başvuru kabul edildi ve test başarısız oldu.

## Web arayüzü (Aşama 5)

Thymeleaf ile sunucu tarafında üretilen sayfalar. İki güvenlik zinciri vardır: `/api/**` için HTTP Basic (oturumsuz,
CSRF yok), web için form girişi + oturum + CSRF koruması. Girişten sonra herkes kendi rolünün paneline gider.

| Sayfa | Erişim | İşlev |
|---|---|---|
| `/`, `/listings/{id}` | herkes | Yayındaki ilanlar (kelime, şehir ve "yalnızca başvurusu açık" filtresiyle arama) ve ilan detayı (öğrenciye "Başvur" butonu) |
| `/register`, `/login` | herkes | Kayıt (yalnızca öğrenci/şirket) ve giriş |
| `/student/cv`, `/student/applications` | öğrenci | CV (eksik alanlar gösterilir), başvurular ve geri çekme |
| `/company`, `/company/listings/new`, `/company/listings/{id}/applications` | şirket | Profil, onay durumu, ilanlar, başvuranların CV'leri ve durum butonları |
| `/career-center` | kariyer merkezi | Onay bekleyen şirketler: onayla / gerekçeyle reddet |
| `/admin/users` | admin | Kullanıcılar ve rol değiştirme (kendi satırında form yok) |

**Arayüz (yenilendi):** harici font/kütüphane kullanılmadan, tamamen bizim sunucumuzdan gelen tek bir CSS dosyası.
Ana sayfada özet sayılar ve kalan gün etiketleri; ilan detayında kontenjan/kabul sayısı, kalan süre ve duruma göre
başvuru alanı (başvurulduysa durum, süre dolduysa veya kontenjan dolduysa uyarı, CV eksikse yönlendirme); öğrencinin
başvurularında aşama göstergesi (Beklemede → İnceleniyor → Mülakat → Sonuç, Kural 7); CV sayfasında doluluk oranı ve
eksik alanların Türkçe adları; şirket panelinde özet kartları ve ilan başına başvuru sayıları; menüde bulunulan sayfanın
vurgulanması; hata sayfalarında da oturumu gösteren üst menü; mobil uyumlu düzen.

İş kuralı hataları sayfada mesaj olarak gösterilir (`#flash-error`, `data-code` = ErrorCode). Selenium testleri için
önemli öğelerin sabit `id`/`class` değerleri vardır (`#apply-button`, `.publish-button`, `.status-button[data-next]` vb.).
`WebPagesIT` (21 test): form girişi ve yönlendirme, CSRF, rol bazlı sayfa erişimi, formlardaki kural mesajları, tüm sayfaların açılması.

## E2E testleri (Aşama 6)

Uygulama gerçek bir HTTP sunucusunda (rastgele port) ve Testcontainers'ın açtığı geçici PostgreSQL ile ayağa kalkar;
testler Selenium WebDriver ile gerçek bir Chrome'u (headless) kullanır. Bir kullanıcı gibi davranırlar: sayfaları açar,
formları doldurur, butonlara tıklar ve ekranda görünen mesajı, durumu ve hata kodunu doğrular. Kayıtla açılamayan
kariyer merkezi hesabı dışında tüm veriler arayüzden oluşturulur. Her test boş veritabanı ve oturumsuz tarayıcıyla başlar.

| Test sınıfı | Senaryolar |
|---|---|
| `StudentJourneyE2E` | Misafirin ilanları görmesi ve girişe yönlendirilmesi; ilan arama ve filtreleme; kayıt → giriş → CV'siz başvuru reddi (Kural 5) → eksik CV → tam CV → başvuru → tekrar başvuru reddi (Kural 4); geri çekme (Kural 7); son tarihi geçmiş ilan (Kural 6); hatalı şifre ve rol yetkisi |
| `CompanyJourneyE2E` | Onaysız şirketin yayınlayamaması → kariyer merkezi onayı → yayın ve ana sayfada görünme (Kural 2); gerekçeli red; başvuruların adım adım değerlendirilmesi, yalnızca izinli durum butonları, kontenjan dolunca kabul reddi ve öğrencinin sonucu görmesi (Kural 3, 7); başka şirketin başvurularına erişememe (Kural 8); ilan kapatma |

- Ortak adımlar (giriş, kayıt, CV doldurma, ilan açma vb.) `E2ETestBase` içindedir; testler sayfadaki sabit `id`/`class`
  değerlerini kullanır, metin ya da sayfa düzenine bağlı değildir.
- Başarısız olan testin ekran görüntüsü ve sayfa HTML'i `target/e2e-screenshots/` altına kaydedilir
  (`ScreenshotOnFailure`); CI'da `e2e-test-reports` artifact'ında bulunur.
- Lokalde tarayıcıyı görerek izlemek için: `./mvnw verify -DskipUnitTests=true -DskipIntegrationTests=true -De2e.headless=false`

## Deploy (Aşama 8)

Veritabanı hiçbir harici servise konmaz; uygulama ve PostgreSQL her zaman bizim kontrolümüzdeki bir Docker ortamında çalışır.

- `Dockerfile`: iki aşamalı imaj (Maven ile paketleme → yalnızca JRE içeren imaj), root olmayan kullanıcı, Docker
  `HEALTHCHECK`. İmajda veri, şifre veya ortam ayarı yoktur.
- `deploy/compose.yaml`: uygulama + PostgreSQL. Veritabanı portu dışarı açılmaz, veriler `internmeet-data` volume'ünde
  kalır. Şifreler `deploy/.env` dosyasından okunur (git'e girmez, örneği `deploy/.env.example`).
- `scripts/deploy.sh`: ortamı başlatır, `/actuator/health` UP olana kadar bekler (veritabanı bağlantısı dahil), duman
  testi yapar (`/`, `/login`, `/api/listings`, giriş yönlendirmesi, API'de 401) ve `/actuator/info`'daki sürümün deploy
  edilen commit olduğunu doğrular. Herhangi biri başarısız olursa uygulama loglarını yazar ve hata koduyla çıkar.

Pipeline'daki `deploy` job'u (yalnızca `main`'e push'ta, önceki tüm aşamalar geçtiyse):
1. Docker imajını kurar (`APP_VERSION` = commit kimliği).
2. İmajı GitHub Actions makinesinde geçici bir PostgreSQL ile ayağa kaldırır ve `scripts/deploy.sh` ile sağlık kontrolü
   ve duman testi yapar; ortam iş bitince silinir.
3. Yalnızca kontroller geçerse imajı `ghcr.io/emir-canswe/internmeet-web:<commit>` ve `:latest` olarak yayınlar.

**Kendi makinemize otomatik deploy (isteğe bağlı, `deploy-self-hosted` job'u):** Repoya bir self-hosted runner
(GitHub → Settings → Actions → Runners) eklenip `SELF_HOSTED_DEPLOY=true` değişkeni ve `DEPLOY_DB_PASSWORD`
(isteğe bağlı `BOOTSTRAP_ADMIN_PASSWORD`, `BOOTSTRAP_CAREER_CENTER_PASSWORD`) secret'ları tanımlanırsa, her başarılı
pipeline yeni imajı o makinede çalıştırır ve sağlık kontrolü yapar. Veriler o makinedeki volume'de kalıcı durur.

Elle deploy (Docker Desktop açık olmalı; Windows'ta Git Bash ile):
```bash
cp deploy/.env.example deploy/.env      # şifreleri değiştirin
scripts/deploy.sh                        # kaynak koddan kurar, başlatır, sağlık kontrolü yapar → http://localhost:8080
docker compose -f deploy/compose.yaml --env-file deploy/.env down   # durdurur (veriler kalır; -v ile silinir)
```

## AI Agent Test (aşama 7)

Kod: `scripts/ai_agent/` (yalnızca Python standart kütüphanesi). LLM: **Ollama + `qwen2.5:3b`**, GitHub Actions
runner'ının içinde çalışır; kod, veri ve raporlar hiçbir harici LLM servisine gönderilmez. Model `actions/cache` ile
saklanır.

`ai-agent-test` job'u uygulamayı + PostgreSQL'i geçici bir test ortamında (`deploy/compose.yaml`) başlatır ve
`agent.py run` çalıştırır:

1. **Gereksinimlerden senaryo üretimi:** README §3.2'deki 8 iş kuralı LLM'e verilir; her kural için izin verilen yol ve
   en az bir yasak deneme içeren anahtar kelime tabanlı senaryo (`register`, `apply`, `change_status`, ...) üretilir.
   Eksik ön koşullar (kayıt, rol) ajan tarafından tamamlanır (`repair`).
2. **Senaryoların uygulamada çalıştırılması:** adımlar REST API'ye gönderilir. Sonuçları LLM değil, kuralları bilen
   deterministik bir **oracle** denetler (ör. kontenjan aşıldı mı, onaysız şirket yayın yapabildi mi, geçersiz durum
   geçişi kabul edildi mi). Senaryo sonunda değişmezler (kabul sayısı ≤ kontenjan vb.) kontrol edilir.
3. **Uyumsuzlukların değerlendirilmesi:** LLM'in beklentisi tutmayan adımlar LLM'e yorumlatılır (uygulama hatası mı,
   test beklentisi mi yanlış) — bilgi amaçlıdır.
4. **Bozuk/beklenmedik girdi (fuzz):** LLM yanlış tip, eksik alan, çok uzun metin, enjeksiyon denemesi gibi istekler
   üretir; uygulamanın bunları 5xx vermeden reddetmesi beklenir.
5. **Eksik test analizi:** projedeki tüm test adları LLM'e verilir; kapsanmayan kenar durumlar önerilir.
6. **Log analizi:** sorun bulunursa uygulama logları LLM'e inceletilip olası neden yazılır.

Rapor pipeline özetine yazılır ve `ai-agent-report` artifact'ı olarak saklanır (`report.md`, `report.json`,
`scenarios.json`). **Karar kuralı:** oracle'ın bulduğu kural ihlali, değişmez ihlali veya sunucu hatası job'u
başarısız yapar ve deploy çalışmaz.

`ai-failure-analysis` job'u: birim/entegrasyon/E2E aşamalarından biri başarısız olursa, test raporlarını ve son
commit'in diff'ini LLM'e inceletir; olası neden, şüpheli değişiklik ve ilgili iş kuralını pipeline özetine yazar
(`demo/pipeline-hata` dalında görülebilir).

Lokal çalıştırma (Ollama kurulu olmalı; makineyi yorabilir):
```bash
ollama pull qwen2.5:3b
python scripts/ai_agent/agent.py run --base-url http://localhost:8080
```

## Kurallar
- Testler isimlendirmeye göre ayrılır: `*Test.java` → birim (`./mvnw test`), `*IT.java` → entegrasyon, `*E2E.java` → uçtan uca (`./mvnw verify`).
- CI'da her aşama yalnızca kendi testlerini çalıştırır (`-DskipUnitTests`, `-DskipIntegrationTests`, `-DskipE2ETests`).
- Herhangi bir job başarısız olursa sonraki job'lar çalışmaz, deploy yapılmaz.
- Deploy yalnızca `main` dalına push'ta çalışır; sağlık kontrolü geçmeyen imaj yayınlanmaz.
- Test raporları her çalıştırmada GitHub Actions artifact'ı olarak saklanır.
- Gece testi: pipeline her gün 22:00'de (Türkiye saati) `schedule` ile kendiliğinden çalışır; kod değişmese de
  tüm testler ve AI ajanı koşar, deploy yapılmaz. Actions → "Run workflow" ile elle de başlatılabilir.
- Dependabot her hafta Maven ve GitHub Actions bağımlılıkları için güncelleme PR'ı açar (`.github/dependabot.yml`);
  bu PR'lar da tüm pipeline'dan geçer.

## Lokal çalıştırma
```bash
cp src/main/resources/application-local.properties.example src/main/resources/application-local.properties
./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # Docker açık olmalı; http://localhost:8080
./mvnw test                 # birim testleri
./mvnw verify               # birim + entegrasyon + E2E testleri (Docker ve Chrome gerekir)
```
Windows'ta `./mvnw` yerine `mvnw.cmd` kullanılır.
