# InternMeet Web – CI/CD ve Yapay Zekâ Destekli Test Otomasyonu

[![CI/CD Pipeline](https://github.com/emir-canswe/internmeet-web/actions/workflows/pipeline.yml/badge.svg?branch=main)](https://github.com/emir-canswe/internmeet-web/actions/workflows/pipeline.yml)

> Bu doküman InternMeet Web projesinin başlangıç dokümanıdır. Projenin amacını, bağlı olduğu mobil
> projeyi (InternMeet Mobile) ve dersin hocası tarafından istenen gereksinimleri bir arada tutar.
> Sonraki tüm tasarım ve geliştirme adımları bu dokümanı temel alır.

---

## 1. Proje Özeti

| | |
|---|---|
| **Proje adı** | InternMeet Web – Öğrenciler için Staj Bulma Platformu (CI/CD ve AI Test Otomasyonu) |
| **Ders projesi** | CI/CD ve Yapay Zekâ Destekli Yazılım Test Otomasyonu |
| **Ana teknoloji** | Java ile geliştirilen web uygulaması |
| **Odak** | Code Commit → Unit Test → Integration Test → E2E Test → AI Agent Test → Deploy akışının uçtan uca otomatik çalışması |
| **Kardeş proje** | InternMeet Mobile (Flutter) – https://github.com/emir-canswe/internmeet-mobile |

---

## 2. Projenin Amacı

### 2.1 Çözülen problem
- Öğrenciler staj ilanlarını farklı sitelerde, sosyal medyada ve tanıdık çevresinde dağınık şekilde arıyor.
- Şirketler stajyer ilanlarını öğrencilere ulaştırmakta ve gelen başvuruları düzenli takip etmekte zorlanıyor.
- Öğrenci, başvurusunun hangi aşamada olduğunu çoğu zaman öğrenemiyor.
- Üniversite kariyer merkezleri hangi şirketlerin güvenilir olduğunu ve öğrencilerin nereye başvurduğunu takip edemiyor.

### 2.2 Çözüm
Şirketlerin **kontenjanlı staj ilanı** açtığı, öğrencilerin **dijital CV**'leri ile bu ilanlara başvurduğu,
başvuru sürecinin uçtan uca takip edildiği ve **kariyer merkezinin** süreci denetlediği bir platform.

### 2.3 Bu web projesinin ders açısından amacı
Bu dersin asıl hedefi uygulamanın kendisinden çok **yazılımın geliştirilmesinden canlıya alınmasına kadar
bütün aşamaları otomatikleştiren bir CI/CD altyapısı** kurmaktır. InternMeet, bu altyapının üzerinde
çalışacağı gerçekçi iş kurallarına sahip bir uygulama olarak seçilmiştir. Kontenjan kontrolü, başvuru
durum geçişleri ve rol bazlı yetkiler; birim, entegrasyon, uçtan uca ve yapay zekâ testleri için
anlamlı test senaryoları üretir.

---

## 3. Bağlı Olduğu Proje: InternMeet Mobile

Aynı fikrin mobil versiyonu, ayrı bir derste (Mobil Uygulama Geliştirme – PDD) geliştirilmektedir.

| | InternMeet Mobile | InternMeet Web (bu proje) |
|---|---|---|
| Ders | Flutter ile Mobil Uygulama Geliştirme – Prompt Driven Development | CI/CD ve Yapay Zekâ Destekli Test Otomasyonu |
| Teknoloji | Flutter, Dart, Firebase (Auth + Firestore) | Java web uygulaması, JUnit, Selenium, CI/CD platformu, LLM |
| Odak | ≥15 koleksiyon, ≥15 ekran, çoklu rol, backend tarafı yetkilendirme, PDD dokümantasyonu | Test otomasyonu ve otomatik CI/CD pipeline'ı |
| Repo | https://github.com/emir-canswe/internmeet-mobile | https://github.com/emir-canswe/internmeet-web |

### 3.1 Mobil projede şu ana kadar yapılanlar
- Flutter projesi kuruldu (Android + iOS), Clean Architecture + SOLID klasör yapısı oluşturuldu.
- PDD dokümanları hazırlandı (`docs/` klasörü):
  - Proje genel bakış, fonksiyonel gereksinimler (FR-* kimlikli), teknik mimari
  - Veritabanı tasarımı: **23 Firestore koleksiyonu**
  - UI/UX: **28 ekran** ve navigasyon akışı
  - Kimlik doğrulama ve yetkilendirme: CRUD yetki matrisi ve Firestore Security Rules taslağı
  - 12 modül dokümanı ve 19 prompt dokümanı
- Ortak kod altyapısı (router, yetki servisi, ortak widget'lar) yazılmaya başlandı.

### 3.2 Web projesinin mobil projeden alacakları
Web projesi **aynı iş alanını, aynı rolleri ve aynı iş kurallarını** kullanır. Böylece gereksinimler
yeniden yazılmaz; mobil projedeki dokümanlar (özellikle `02-functional-requirements.md`,
`06-authentication-authorization.md`) web projesi için de kaynak olarak kullanılır.

**Roller:**
| Rol | Açıklama |
|---|---|
| Admin | Kullanıcıları, rolleri ve sistem verilerini yönetir |
| Kariyer Merkezi | Şirket kayıtlarını onaylar/reddeder, ilanları denetler |
| Şirket Yetkilisi | Staj ilanı açar, kontenjan belirler, başvuruları değerlendirir |
| Öğrenci | CV'sini oluşturur, ilan arar ve başvurur, başvuru durumunu takip eder |
| Misafir | Giriş yapmadan yalnızca ilanları görüntüler |

**Testlerde kullanılacak temel iş kuralları:**
1. Kayıtta yalnızca `öğrenci` veya `şirket` rolü seçilebilir; kullanıcı kendi rolünü değiştiremez.
2. Şirket, kariyer merkezi onaylamadan ilan yayınlayamaz.
3. Bir ilanda kabul edilen başvuru sayısı kontenjanı aşamaz.
4. Öğrenci aynı ilana yalnızca bir kez başvurabilir.
5. Öğrenci başvuru yapabilmek için CV'sinin zorunlu alanlarını doldurmuş olmalıdır.
6. Son başvuru tarihi geçen ilana başvuru yapılamaz.
7. Başvuru durum geçişleri sabittir: `Beklemede → İnceleniyor → Mülakat → Kabul / Red`; öğrenci sonuçlanmamış başvurusunu geri çekebilir.
8. Şirket yalnızca kendi ilanlarına gelen başvuruları görebilir.

---

## 4. Hocanın İstedikleri (Ders Gereksinimleri)

### 4.1 Teknolojik altyapı
| Teknoloji | Açıklama |
|---|---|
| Java | Uygulama dili |
| Web uygulaması | Uygulama türü |
| JUnit | Birim testleri |
| Selenium | Tarayıcı üzerinden uçtan uca testler |
| CI/CD platformu ve otomasyon aracı | Pipeline'ın otomatik çalışması |
| Ücretsiz LLM servisleri veya yerel LLM modelleri | AI Agent testleri |

> Hoca bunları temel öneri olarak vermiştir; projenin ihtiyacına göre farklı araçlar da kullanılabilir.

### 4.2 CI/CD pipeline aşamaları

```
Code Commit → Unit Test → Integration Test → E2E Test → AI Agent Test → Deploy
```

**Herhangi bir aşamada hata olursa pipeline durur, hata raporlanır ve uygulama deploy edilmez.**

| # | Aşama | Hocanın beklentileri |
|---|---|---|
| 1 | **Code Commit** | Kod değişiklikleri Git ile yönetilir. Commit ve push yapılır. Yeni kod değişikliği pipeline'ı otomatik tetikler. |
| 2 | **Unit Test** | Bağımsız Java sınıf ve metotları için JUnit ile birim testleri yazılır. Başarılı ve başarısız sonuçlar raporlanır. Hata olursa pipeline durur. |
| 3 | **Integration Test** | Farklı katmanların birlikte çalışması test edilir. Veritabanı ve servis entegrasyonları doğrulanır. API çağrıları ve bileşenler arası veri akışı test edilir. Entegrasyon hataları tespit edilir. |
| 4 | **E2E Test** | Kullanıcı senaryoları oluşturulur. Web arayüzünde yapılan işlemler Selenium ile otomatik test edilir. Kullanıcı işlemleri baştan sona doğrulanır. |
| 5 | **AI Agent Test** | Bir AI Agent geliştirilir. Örnek görevleri: fonksiyonel gereksinimlerden test senaryosu üretmek, mevcut testlerdeki eksikleri bulmak, senaryoları uygulama üzerinde çalıştırmak, beklenmeyen davranış ve hataları tespit etmek, test sonuçlarından anlamlı rapor üretmek, hata durumunda logları inceleyip olası nedeni değerlendirmek. Ücretsiz LLM API'leri veya yerel modeller kullanılabilir; seçim öğrenciye bırakılmıştır. |
| 6 | **Deploy** | Tüm testler geçerse uygulama otomatik build edilir, paketlenir ve test veya canlı ortama deploy edilir. Deployment'ın başarılı olduğu doğrulanır. |

> Hocanın vurgusu: Yapay zekâ burada yalnızca **kod üretim aracı olarak değil, test sürecinde aktif rol alan bir test ajanı** olarak kullanılmalıdır.

### 4.3 Projenin nihai hedefi
Yukarıdaki akışın **uçtan uca otomatik** çalışması. Bir test aşaması başarısız olursa sonraki aşamalara
geçilmemesi ve hatanın raporlanması.

### 4.4 Kazanılması hedeflenen yetkinlikler
- CI/CD pipeline tasarımı ve yönetimi
- Java ile web uygulaması geliştirme
- JUnit ile birim test otomasyonu
- Entegrasyon testi geliştirme
- Selenium ile web arayüzü test otomasyonu
- Yapay zekâ ve LLM entegrasyonu
- AI Agent mimarisi ve geliştirilmesi
- Test sonuçlarının raporlanması ve analizi
- Otomatik build, test ve deployment süreçleri

### 4.5 Çalışma yaklaşımı
- Öncelik yalnızca bir uygulama ortaya çıkarmak değil; yazılım geliştirme yaşam döngüsünün aşamalarını
  birbirine bağlayan **sürdürülebilir ve otomatik** bir altyapı kurmak.
- Test otomasyonu ve CI/CD süreçlerine odaklanmak, farklı araçları araştırmak, AI destekli teste
  yaratıcı fikirlerle katkı sağlamak.

### 4.6 Teslim bilgisi
**9 Aralık Çarşamba 23:59**'a kadar Excel'e girilecekler:
- Proje adı
- Proje açıklaması
- GitHub repo linki

---

## 5. Gereksinimlerin Projedeki Karşılığı

> Başlangıçta öneri olarak yazılan bu bölüm, yapılan seçimlere göre güncellendi. Aşamaların ayrıntısı ve
> test sınıflarının listesi: [docs/ROADMAP.md](docs/ROADMAP.md).

| Hocanın istediği | InternMeet Web'deki önerilen karşılığı |
|---|---|
| Java web uygulaması | Java 21 + Spring Boot 4: REST API ve Thymeleaf ile sunucu tarafı web arayüzü; Spring Security ile rol bazlı yetki (API'de HTTP Basic, web'de form girişi + CSRF) |
| Veritabanı | PostgreSQL 17 + Flyway; testlerde Testcontainers ile gerçek PostgreSQL. Veritabanı harici bir servise konmaz. |
| Unit Test | JUnit 5 + Mockito: iş kuralları (kontenjan kontrolü, durum geçiş politikası, CV doluluk hesabı, validasyonlar) |
| Integration Test | Spring Boot Test + MockMvc + gerçek veritabanı: API uç noktaları, servis–repository–veritabanı akışı, yetkisiz istek senaryoları |
| E2E Test | Selenium WebDriver (headless Chrome): kayıt → CV doldurma → başvuru; şirket onayı → ilan yayınlama → başvuru değerlendirme; ilan arama; hata anında ekran görüntüsü |
| AI Agent Test | Ücretsiz LLM API'si (ör. Google Gemini ücretsiz katman, Groq) veya yerel model (Ollama). Ajan; gereksinimleri okuyup test senaryosu üretir, eksik testleri bulur, senaryoları çalışan uygulamada dener, sonuçları ve hata loglarını analiz edip rapor yazar. |
| CI/CD platformu | GitHub Actions: her push'ta aşamalar sırayla çalışır, biri başarısız olursa sonrakiler çalışmaz |
| Deploy | Docker imajı → test ortamında uygulama + PostgreSQL ile ayağa kaldırma, `/actuator/health` ve duman testi → geçerse GitHub Container Registry'ye yayın. İsteğe bağlı: kendi makinemize (self-hosted runner) otomatik deploy |
| Raporlama | JUnit/Surefire raporları, Selenium ekran görüntüleri, AI Agent raporu: pipeline çıktısı olarak saklanır |

### 5.1 Web versiyonunun kapsamı (öneri)
Bu derste odak test ve CI/CD olduğu için web versiyonu, mobil projenin **çekirdek akışlarını** kapsar:
- Kayıt / giriş / çıkış ve rol bazlı erişim
- Öğrenci CV'si (kişisel bilgiler, eğitim, yetenek)
- Şirket profili ve kariyer merkezi onayı
- Staj ilanı oluşturma, listeleme, arama/filtreleme
- Başvuru yapma, başvuru durumunu değiştirme (kontenjan kontrolü dahil)
- Admin: kullanıcı ve rol yönetimi

### 5.2 Kararlar
- [x] Arayüz teknolojisi: sunucu tarafı şablon (Thymeleaf); ayrı bir frontend yok.
- [x] Veritabanı: web, mobilden ayrı kendi PostgreSQL veritabanıyla çalışır; veriler yalnızca bizim tarafımızda durur.
- [x] AI Agent için LLM: yerel model (Ollama + `qwen2.5:3b`), CI runner'ında çalışır; kod ve veri harici bir LLM servisine gönderilmez.
- [x] Deploy hedefi: Docker; harici barındırma servisi yerine test ortamı + kendi makinemiz (veritabanı dışarı çıkmaz).

---

## 6. Excel İçin Önerilen Bilgiler

> **Proje adı:** InternMeet Web – Staj Bulma Platformu için CI/CD ve AI Destekli Test Otomasyonu
>
> **Açıklama:** Üniversite öğrencilerinin staj bulmasını kolaylaştıran Java tabanlı web uygulaması.
> Şirketler kontenjanlı staj ilanı açar, öğrenciler başvurur, kariyer merkezi şirketleri onaylar.
> Proje; GitHub Actions üzerinde JUnit birim testleri, entegrasyon testleri, Selenium uçtan uca testleri
> ve LLM tabanlı bir AI test ajanından oluşan, herhangi bir aşama başarısız olursa deploy'u durduran
> otomatik bir CI/CD pipeline'ı içerir.
>
> **GitHub:** https://github.com/emir-canswe/internmeet-web

---

## 7. Durum

| Aşama | Durum |
|---|---|
| Code Commit → Unit Test → Integration Test → E2E Test | ✅ GitHub Actions'ta her push'ta çalışıyor |
| AI Agent Test | ✅ Yerel LLM (Ollama) ile senaryo üretimi, çalıştırma, bozuk girdi denemesi, eksik test ve log analizi |
| Deploy | ✅ `main` dalına push'ta, sağlık kontrolü geçerse |

Lokal çalıştırma ve testler için: [docs/ROADMAP.md](docs/ROADMAP.md#lokal-çalıştırma).
