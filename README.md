# Emlak CRM, Sesli Not ve Ortak Portföy Havuzu Platformu (SaaS) — Teknik & Ürün Mimari Dokümanı

Bu doküman; emlak danışmanlarının sahada (mobil ve masaüstü) müşteri, görüşme, proje ve portföy verilerini tek bir merkezde toplaması, sesli notlarını otomatik olarak yazıya döktürmesi ve çok kiracılı (multi-tenant) bir SaaS yapısında diğer emlakçılarla ortak portföy kümesi oluşturması için hazırlanmış **uçtan uca sistem ve faz yol haritası** dokümanıdır.

> **Temel Prensipler**
> * MVP yalnızca **Faz 1**'dir.
> * **Faz 1–5 yapay zeka (LLM) içermez.** Veriler kullanıcıdan **formlarla** alınır; sesli notlar yalnızca **sunucuda lokal çalışan** bir ses → yazı motoruyla metne çevrilip açıklama alanına eklenir. Puanlama, eşleştirme ve uyarılar **kural tabanlıdır**.
> * Yapay zeka destekli otomatik çıkarım ve yorumlama **Faz 6**'da, **opsiyonel bir eklenti** olarak gelir; kapalıyken sistem eksiksiz çalışır.
> * Sistem ilk günden itibaren çok kiracılı (`tenant_id`) ve ortak portföy havuzuna (`shared pool`) evrilebilecek şekilde tasarlanır.
> * Altyapı minimumdur: **PostgreSQL + tek backend + tek frontend**. Ayrı kuyruk, cache, arama veya vektör servisi yoktur.

---

## 1. Vizyon ve Temel İş Akışları

### 1.1. Müşteri & Görüşme Yönetimi (Sesli Not + Form)
* Danışman hem mobil (PWA) hem web/masaüstü arayüzden müşteri kartını açar veya hızlı not ekranında müşteriyi arayıp seçer (yoksa yeni müşteri formu açılır).
* **Sesli not:** Danışman tek tuşla konuşur. Örneğin: *"Ahmet Bey aradı, İncek Royal ile ilgileniyor, bütçesi 14 milyon civarı. Yarın 15:00'te ödeme planını konuşacağız."*
* Sistem:
  1. Ses kaydını sunucuda lokal ses → yazı motoruyla metne çevirir.
  2. Metni, tarih ve kaynak etiketiyle müşterinin **görüşme geçmişine** ve **açıklama** alanına ekler (eski kayıtlar korunur).
  3. Danışman metni düzeltebilir.
* **Yapılandırılmış alanlar formla girilir:** sıcaklık durumu (`Soğuk`, `Ilık`, `Sıcak`, `Olumlu`, `Pasif`), **0–100 sıcaklık puanı**, bütçe (alt-üst limit, para birimi, takas/kredi notu), proje etiketleri.
* **Takip:** Aynı ekrandaki "Geri dönüş / Arama planla" formundan tarih-saat ve konu girilir; sistem **Yarın Yapılacaklar / Görevler & Takvim** ekranına görev ekler.

### 1.2. Proje Bazlı Yönetim & Hazır Müşteri Sunum Metni
* Proje bazlı kategoriler ve detay kartları bulunur (ör. *Cuse 1070*, *İncek Royal*, *İncek Zirve* vb.).
* Müşteri kartlarında ilgili proje etiketleri ve **bütçe kutucuğu** yer alır.
* **Proje Sayfası:** Konum, m², oda tipleri, fiyat aralıkları, ödeme planları, teslim tarihi ve avantajlar **form alanlarıyla** girilir. Danışman projeyi sesli de anlatabilir; anlatım metne çevrilip proje açıklamasına eklenir.
* Proje alanlarından **şablon tabanlı** kısa sunum/paylaşım metni üretilir; tek tıkla kopyalanıp WhatsApp/SMS ile paylaşılır.
* Proje sayfasına görseller yüklenir ve paylaşım akışına bağlanır.

### 1.3. Klasik Gayrimenkul: Arayış, Hazır Portföy ve Eşleştirme (Match)
* İki ana akış:
  1. **Arayışlar:** Müşterinin aradığı bölge, ilçe/mahalle, m², oda sayısı, bütçe, tapu/kullanım durumu, aciliyet — formla kaydedilir.
  2. **Hazır Portföyler:** Satılık/kiralık mevcut mülkler formla kaydedilir.
* Her iki kayda da sesli not eklenebilir (metne çevrilip açıklamaya yazılır).
* **Eşleştirme:** Arayışlar ile portföyler bölge, bütçe toleransı, m², oda sayısı ve mülk tipine göre **kural tabanlı** puanlanır (0–100); eşleşmeler listelenir ve görüşme/sunum aksiyonuna dönüştürülür.

### 1.4. WhatsApp, Rehber Aktarımı ve Çok Kiracılı (SaaS) Ortak Havuz
* Danışman telefon rehberini (vCard/CSV) sisteme aktararak müşteri tabanını oluşturur.
* WhatsApp sohbet dışa aktarımları (`.txt/.zip`) içe aktarılır ve ilgili müşterinin görüşme geçmişine eklenir.
* **SaaS & Ortak Küme Modeli:**
  * Ana yönetici/kurucu ofis sistemi yönetir; diğer emlak ofisleri/danışmanlar sisteme kiracı (`Tenant`) olarak dahil olur.
  * Her ofisin müşteri/görüşme verisi **izole** kalır; izin verilen **ortak portföy / arz-talep kümesinde** (`Shared Pool`) emlakçılar arası ortak envanter ve eşleştirme ağı kurulur.
  * Görünürlük kuralları: `PRIVATE`, `POOL_MASKED`, `POOL_OPEN`.

---

## 2. Teknoloji Seçimleri

| Katman | Seçim | Not |
|---|---|---|
| Veritabanı | **PostgreSQL** | Tenant izolasyonu için Row-Level Security, bulanık arama için `pg_trgm` |
| Backend | **Java 25 + Spring Boot 4** | Modüler monolit; Spring Security (JWT), Spring Data JPA (Hibernate `@TenantId`), Flyway |
| Arka plan işleri | **JobRunr** (Postgres üzerinde) | Ses → yazı işleri, zamanlanmış hatırlatmalar; ayrı kuyruk servisi yok |
| Ses → Yazı | **whisper.cpp** (lokal, `whisper-jni` ile backend içinde) | Dış servis yok, ses kaydı sunucudan çıkmaz (KVKK) |
| Frontend | **React + Vite + TypeScript (PWA)** | Mobilde uygulama gibi kurulur; mikrofon kaydı tarayıcıdan |
| Dosya depolama | Sunucu diski (ileride S3 uyumlu depolamaya taşınabilir) | Ses kayıtları ve görseller |
| Yardımcı kütüphaneler | libphonenumber, Apache POI, OpenCSV, ez-vcard | Telefon normalizasyonu, Excel/CSV, vCard |
| Test | JUnit + Testcontainers | Gerçek Postgres ile tenant izolasyon testleri |

---

## 3. Yüksek Seviyeli Sistem Mimarisi

```text
+-----------------------------------------------------------------------+
|                    FRONTEND (React PWA)                               |
|  - Müşteri Kartı & Formlar        - Proje & Portföy Ekranları         |
|  - Tek Tuş Ses Kaydı              - Yarın Yapılacaklar / Takvim       |
|  - Eşleştirme & SaaS Yönetim Paneli                                   |
+-----------------------------------+-----------------------------------+
                                    | HTTPS / REST
                                    v
+-----------------------------------------------------------------------+
|                 BACKEND (Spring Boot, modüler monolit)                |
|  Auth / RBAC / Tenant Context (JWT: tenant_id, user_id, role)         |
|  Modüller: customer, interaction, task, project, listing,             |
|            matching, import, tenant, audit                            |
|  Arka plan işleri (JobRunr): ses -> yazı (whisper.cpp), hatırlatma    |
+-------------------+-------------------------------+-------------------+
                    |                               |
                    v                               v
+-------------------------------+   +-----------------------------------+
|         POSTGRESQL            |   |        DOSYA DEPOLAMA             |
| - İlişkisel veri + RLS        |   | - Ses kayıtları                   |
| - İş kuyruğu tabloları        |   | - Proje / portföy görselleri      |
| - pg_trgm bulanık arama       |   |                                   |
+-------------------------------+   +-----------------------------------+

Faz 6 (opsiyonel): backend içinde "ai" modülü -> harici LLM API
```

---

## 4. Faz Bazlı Geliştirme Yol Haritası

### Faz 1 — MVP (Çekirdek CRM, Sesli Not, Sıcaklık Puanı ve Takvim)
**Hedef:** Danışmanın günlük iş yükünü anında hafifleten, sahada sesli not ve formlarla müşterilerini ve yarınki aramalarını yönetebileceği çalışan ilk sürüm.

* **Kimlik & Temel Yapı:** Kullanıcı girişi, temel tenant yapısı, rol tanımları (`SUPER_ADMIN`, `TENANT_ADMIN`, `AGENT`).
* **Müşteri Kartı:** Ad Soyad, Telefon, Durum/Sıcaklık, Sıcaklık Puanı (0–100), Bütçe, Proje etiketi ve Açıklama — hepsi formla düzenlenir.
* **Sesli Not → Açıklama:**
  * Mobil ve web üzerinden ses kaydı alma veya metin yazma.
  * Ses kaydının lokal motorla metne çevrilmesi ve tarih/kaynak etiketiyle görüşme geçmişine + açıklamaya eklenmesi.
* **Görev & Yarın Yapılacaklar / Takvim:**
  * Formdan girilen geri dönüş tarih-saatiyle görev/hatırlatıcı oluşturma.
  * "Yarın Yapılacaklar" listesi (kim, hangi numara, saat kaçta, hangi proje/konu için aranacak).
* **Temel Liste & Filtreleme:** Sıcaklığa, puana, projeye ve arama tarihine göre listeleme ve arama.

### Faz 2 — Proje Yönetimi, Görseller ve Klasik Portföy/Arayış
**Hedef:** Proje satış süreçlerini hızlandırmak ve klasik gayrimenkulde arayış + portföy kayıtlarını bir araya getirmek.

* **Proje Modülü:**
  * Proje kartları ve kategori/etiket sistemi.
  * Proje detaylarının formla girilmesi; sesli anlatımın metne çevrilip proje açıklamasına eklenmesi.
  * Proje alanlarından şablon tabanlı sunum/paylaşım metni (kopyala / paylaş).
  * Proje görselleri yükleme, sıralama ve proje kartıyla ilişkilendirme.
* **Klasik Gayrimenkul — Arayış & Hazır Portföy:**
  * Arayış kayıt formu (bölge, bütçe, m², oda, kullanım/tapu, aciliyet, notlar).
  * Hazır Portföy kayıt formu ve mülk detayları/görselleri.
  * Müşteri kartlarıyla arayış ve portföy kayıtlarının ilişkilendirilmesi.

### Faz 3 — Kural Tabanlı Eşleştirme, Rehber ve WhatsApp Aktarımı
**Hedef:** Veri girişini rehber ve WhatsApp aktarımlarıyla hızlandırmak; arayış-portföy eşleştirmesini otomatikleştirmek.

* **Eşleştirme (Matching) Motoru:** Arayış ve portföyler arasında kriter bazlı uygunluk skoru (0–100), eşleşme gerekçeleri ve öneri listesi.
* **Rehber Aktarımı:** vCard/CSV ile toplu kişi aktarma, telefon normalizasyonu, yinelenen kayıt tespiti ve birleştirme.
* **WhatsApp Aktarımı:** Sohbet dışa aktarımlarının (`.txt/.zip`) içe alınması, telefon numarasıyla müşteriye bağlanması ve görüşme geçmişinde gösterilmesi.

### Faz 4 — Çok Kiracılı SaaS Altyapısı ve Ortak Portföy Kümesi
**Hedef:** Sistemin platform sahibince yönetilen, diğer emlakçıların katıldığı ve ortak portföy/eşleştirme havuzu sunan çok kiracılı bir SaaS ürününe dönüşmesi.

* **Multi-Tenant SaaS Yönetimi:** Ofis/ekip yönetimi, kullanıcı davet ve roller, abonelik/kota (kullanıcı sayısı, ses → yazı dakikası, depolama) ve Super Admin paneli.
* **Ortak Küme (Shared Pool) & Görünürlük:**
  * **Özel (`PRIVATE`):** Sadece kendi ofisinde görünür.
  * **Ortak Havuz — İletişim Gizli (`POOL_MASKED`):** Detaylar ve eşleşme görünür; iletişim bilgisi talep/onay ile açılır.
  * **Ortak Havuz — Açık (`POOL_OPEN`):** Tanımlı ortak ağda doğrudan görünür.
* **Çapraz Eşleştirme & İşbirliği:** Ofisler arası eşleşme bildirimleri, iletişim talebi akışı ve kaynak/komisyon notları.

### Faz 5 — Bildirimler, Analitik ve Dış Ekosistem
**Hedef:** Proaktif (kural tabanlı) hatırlatmalar, performans analitiği ve veri taşınabilirliği.

* **Bildirimler:** Günlük sabah özeti (bugünkü aramalar, geciken takipler, yeni eşleşmeler), belirli süre temas edilmeyen `Sıcak/Olumlu` müşteriler için uyarı, push bildirimleri.
* **Analitik & Raporlama:** Proje bazlı talep yoğunluğu, bütçe dağılımı, sıcaklık hunisi, danışman görüşme/dönüşüm metrikleri.
* **Dış Entegrasyonlar:** Excel/CSV dışa aktarım, denetim kaydı (`Audit Log`).

### Faz 6 — Yapay Zeka Eklentisi (Opsiyonel)
**Hedef:** Önceki fazlarda formla yapılan işleri, isteyen ofisler için yapay zekayla hızlandırmak. Ofis bazında açılıp kapatılabilir; AI çıktıları her zaman **öneri/taslak** olarak sunulur ve kullanıcı onayı olmadan kayda yazılmaz.

* **Görüşme Notundan Otomatik Form Doldurma:** Transkriptten müşteri eşleşmesi, bütçe, proje, sıcaklık ve takip tarihinin çıkarılıp formun önceden doldurulması.
* **Not Düzenleme & Sıcaklık Önerisi:** Açıklamanın düzenli cümlelerle özetlenmesi, puan/sıcaklık önerisi.
* **AI Sunum Metni:** Proje anlatımından yapılandırılmış veri ve ikna edici paylaşım metni.
* **WhatsApp Yorum Agent'ı:** Sohbetlerden niyet, bütçe/bölge ipucu, tereddüt/aciliyet sinyallerinin ayrı bir "AI Yorumu" alanına özetlenmesi.

---

## 5. Çekirdek Veri Modeli (Kavramsal)

| Varlık | Temel Alanlar | İlişkiler |
|---|---|---|
| **Tenant** (Ofis/Kiracı) | `id`, `name`, `plan`, `pool_policy`, `status` | Users, Customers, Projects, Listings, Inquiries |
| **User** (Kullanıcı) | `id`, `tenant_id`, `name`, `email`, `phone`, `role` | Tasks, Interactions |
| **Customer** (Müşteri) | `id`, `tenant_id`, `full_name`, `phone`, `temperature` (`COLD`/`WARM`/`HOT`/`POSITIVE`/`PASSIVE`), `heat_score` (0–100), `budget_min`, `budget_max`, `currency`, `description`, `last_contact_at` | Interactions, Tasks, Projects, Inquiries |
| **Interaction** (Görüşme/Not) | `id`, `tenant_id`, `customer_id`, `user_id`, `source` (`VOICE`/`TEXT`/`WHATSAPP`), `audio_path`, `transcript`, `transcription_status`, `created_at` | Customer |
| **Task** (Görev/Takvim) | `id`, `tenant_id`, `user_id`, `customer_id`, `title`, `due_at`, `status` | Customer, User |
| **Project** (Proje) | `id`, `tenant_id`, `name`, `tag`, `location`, `room_types`, `price_min`, `price_max`, `payment_plan`, `delivery_date`, `description`, `status` | ProjectMedia, Customers |
| **ProjectMedia** (Proje Görseli) | `id`, `project_id`, `path`, `caption`, `sort_order` | Project |
| **Inquiry** (Arayış) | `id`, `tenant_id`, `customer_id`, `city`, `district`, `neighborhood`, `budget_min`, `budget_max`, `sqm_min`, `sqm_max`, `rooms`, `sharing_scope` (`PRIVATE`/`POOL_MASKED`/`POOL_OPEN`), `notes` | Customer, Matches |
| **Listing** (Hazır Portföy) | `id`, `tenant_id`, `owner_user_id`, `title`, `city`, `district`, `price`, `sqm`, `rooms`, `sharing_scope`, `status` | ListingMedia, Matches |
| **Match** (Eşleştirme) | `id`, `inquiry_id`, `listing_id`, `score` (0–100), `match_reasons`, `status` | Inquiry, Listing |

> Faz 6'da `Customer` tablosuna ayrı bir `ai_comment` alanı ve AI önerilerini tutan tablo eklenir; danışmanın kendi açıklaması ile AI çıktısı asla aynı alanda tutulmaz.

---

## 6. Ses İşleme, Kurallar ve Güvenlik

### 6.1. Ses → Yazı Akışı (Faz 1'den itibaren)
```text
Tarayıcıda kayıt -> yükleme -> Interaction (PENDING) -> arka plan işi
  -> whisper.cpp (lokal) -> transcript -> açıklamaya tarih/kaynak etiketiyle ekleme (DONE)
```
* Ses kaydı ve metin sunucudan dışarı çıkmaz.
* Mevcut açıklama asla silinmez; yeni metin tarih ve kaynak etiketiyle eklenir; danışman düzeltebilir.

### 6.2. Sıcaklık ve Puanlama
* Etiket (`Soğuk`, `Ilık`, `Sıcak`, `Olumlu`, `Pasif`) ve sayısal puan (0–100) danışman tarafından formla girilir.
* Faz 5'te kural tabanlı uyarılar (ör. X gündür temas edilmeyen sıcak müşteri) eklenir.

### 6.3. Veri Güvenliği, İzin ve KVKK
* Ses kayıtları, rehber verileri ve WhatsApp mesajları hassas kişisel veri içerir; erişim yetkisi (RBAC), tenant izolasyonu (RLS) ve silme/saklama politikaları uygulanır.
* Ortak havuzda veri paylaşımı açık kurala/onaya dayanır.
* Faz 6 açıldığında hangi verinin harici bir AI servisine gönderileceği ofis bazında açıkça onaylanır.
