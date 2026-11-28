# Emlak CRM, Sesli Asistan ve Ortak Portföy Havuzu Platformu (SaaS) — Teknik & Ürün Mimari Dokümanı

Bu doküman; emlak danışmanlarının sahada (mobil ve masaüstü) WhatsApp, sesli not, rehber ve görüşme verilerini tek bir merkezde toplaması, yapay zeka destekli otomatik CRM/takvim/proje/portföy güncellemeleri yapması ve çok kiracılı (multi-tenant) bir SaaS yapısında diğer emlakçılarla ortak veri/portföy kümesi oluşturması için hazırlanmış **uçtan uca sistem ve faz yol haritası** dokümanıdır.

> **Temel Prensip:** MVP yalnızca **Faz 1**'dir. Sistem ilk günden itibaren çok kiracılı (`tenant_id`), olay güdümlü (`event-driven`), ses/metin/görsel işleyebilen ve ortak portföy havuzuna (`shared pool`) evrilebilecek şekilde tasarlanır.

---

## 1. Vizyon ve Temel İş Akışları

### 1.1. Müşteri & Görüşme Yönetimi (Sesli / Metin Giriş ile Otomatik Güncelleme)
* Danışman hem mobil uygulamadan hem web/masaüstü arayüzden **tek bir hızlı not/ses alanı** açar.
* Örneğin: *"Ahmet Yılmaz aradı, 0532... numarası. İncek Royal projesiyle ilgileniyor, bütçesi 14 milyon TL civarı. Yarın saat 15:00'te ödeme planını konuşmak için tekrar arayacağım."*
* Sistem:
  1. Ses kaydını metne çevirir (STT) ve/veya ham metni işler.
  2. Mevcut müşteriyi ad/soyad/telefon/ilgi alanı üzerinden eşleştirir; yoksa yeni müşteri kaydı açar.
  3. Açıklama alanını düzenli, okunabilir ve yapılandırılmış özet cümlelerle günceller; bütçe, proje etiketi ve dönüş/arama notlarını ayrıştırır.
  4. Müşteri sıcaklığını (`Soğuk`, `Ilık`, `Sıcak`, `Olumlu`, `Pasif` vb.) ve **0–100 arası sıcaklık puanını** görüşme sıklığı, bütçe netliği ve geri dönüş sinyallerine göre günceller.
  5. Takip/arama gerekiyorsa **Yarın Yapılacaklar / Görevler & Takvim** ekranına saatli/günlük görev ekler ve danışmana günlük arama/görüşme planı sunar.

### 1.2. Proje Bazlı Yönetim & Hazır Müşteri Sunum Metni
* Proje bazlı kategoriler ve detay kartları bulunur (ör. *Cuse 1070*, *İncek Royal*, *İncek Zirve* vb.).
* Müşteri kartlarında ilgili proje etiketleri ve **bütçe kutucuğu** (alt-üst limit, para birimi, takas/kredi notu) yer alır.
* **Proje Sayfası:** Danışman ses kaydını açıp projeyi tüm detaylarıyla (konum, m², oda tipleri, fiyat aralıkları, ödeme planları, teslim tarihi, avantajlar) anlatır.
* Yapay zeka bu ses kaydından yapılandırılmış proje verisi ve müşteriyle tek tıkla paylaşılabilecek **kısa/hazır sunum/açıklama metni** üretir.
* Proje sayfasına proje görselleri yüklenir ve sunum/paylaşım akışına bağlanır.

### 1.3. Klasik Gayrimenkul: Arayış, Hazır Portföy ve Eşleştirme (Match)
* Klasik gayrimenkul modülü iki ana akışa ayrılır:
  1. **Arayışlar:** Müşterinin ne aradığı (bölge, ilçe/mahalle, m², oda sayısı, bütçe, tapu/kullanım durumu, aciliyet) kayıt altına alınır.
  2. **Hazır Portföyler:** Satılık/kiralık mevcut mülkler kayıt altına alınır.
* **Eşleştirme (Matching):** Arayışlar ile portföyler; bölge, bütçe, metrekare, nitelik ve **kişi/isim/danışman/kaynak** bağlamında eşleştirilir. Eşleşme skoru üretilir, potansiyel eşleşmeler listelenir ve görüşme/sunum aksiyonuna dönüştürülür.

### 1.4. WhatsApp, Rehber Aktarımı ve Çok Kiracılı (SaaS) Ortak Havuz
* Danışman telefon rehberini sisteme aktararak müşteri tabanını oluşturur.
* WhatsApp üzerinden gelen mesajlar/kanallar entegre edilir (veya dışa aktarım/webhook/bağlayıcı akışlarıyla işlenir).
* Bir **Analiz / Yorum Agent'ı**, WhatsApp konuşmalarındaki niyeti, bütçe/bölge ipuçlarını, ilgisizlik veya aciliyet sinyallerini okuyarak müşteri kartına **ek yorum/içgörü** ekler (mevcut notları ezmeden ayrı bir "AI / WhatsApp Yorumu" katmanı olarak).
* **SaaS & Ortak Küme Modeli:**
  * Ana yönetici/kurucu ofis sistemi yönetir ve diğer emlak ofisleri/danışmanlar sisteme kiracı (`Tenant`) olarak dahil olur.
  * Her ofisin kendi özel müşteri/görüşme verisi **izole** kalırken, izin verilen **ortak portföy / arz-talep kümesinde** (`Shared Pool`) emlakçılar arası ortak envanter ve eşleştirme ağı kurulur.
  * Veri paylaşımında görünürlük kuralları (`Private`, `Pool-Shared`, `Anonymized/Masked Contact`) net tanımlanır.

---

## 2. Yüksek Seviyeli Sistem Mimarisi

```text
+-----------------------------------------------------------------------+
|                        İSTEMCİ KATMANI                                |
|  [Mobil Uygulama (iOS/Android)]   [Web / Masaüstü Paneli]           |
|   - Tek Tuş Ses Kaydı & Hızlı Not - Proje & Portföy Ekranları         |
|   - Yarın Yapılacaklar / Takvim   - Eşleştirme & SaaS Yönetim Paneli  |
+-----------------------------------+-----------------------------------+
                                    | HTTPS / REST / WebSocket
                                    v
+-----------------------------------------------------------------------+
|                     API GATEWAY & AUTH / RBAC / TENANCY               |
|  - JWT + Tenant Context (tenant_id, user_id, role)                    |
|  - Rate Limiting, Audit Log, KVKK / Gizlilik Politikaları             |
+---+---------------+---------------+---------------+-------------------+
    |               |               |               |
    v               v               v               v
[CRM & Takvim] [Proje & Medya] [Portföy & Match] [İçe Aktarım & WA]
    |               |               |               |
    +---------------+-------+-------+---------------+
                            |
                            v
              +---------------------------+
              |   MESAJ KUYRUĞU / EVENT   |
              |  (Asenkron İş & Agentler) |
              +-------------+-------------+
                            |
        +-------------------+-------------------+
        |                                       |
        v                                       v
+-------------------------------+   +-----------------------------------+
|      AI ORCHESTRATION         |   |          VERİ KATMANI             |
| - STT (Ses -> Metin)          |   | - İlişkisel DB (PostgreSQL)       |
| - Intent & Entity Extractor   |   | - Nesne Depolama (Görsel/Ses)    |
| - CRM Güncelleyici Agent      |   | - Arama / Filtre / Vector Index   |
| - WhatsApp Yorum Agent'ı      |   +-----------------------------------+
| - Eşleştirme (Match) Skorlama |
+-------------------------------+
```

---

## 3. Faz Bazlı Geliştirme Yol Haritası

### Faz 1 — MVP (Çekirdek CRM, Sesli Görüşme Notu, Sıcaklık Skoru ve Takvim)
**Hedef:** Danışmanın günlük iş yükünü anında hafifleten, sahada ses kaydıyla müşterilerini ve yarınki aramalarını yönetebileceği çalışan ilk sürüm.

* **Kimlik & Temel Yapı:** Kullanıcı girişi, temel tenant yapısı, rol tanımları (Admin, Danışman).
* **Müşteri Kartı:** Ad Soyad, Telefon, Durum/Sıcaklık (`Soğuk`, `Ilık`, `Sıcak`, `Olumlu`, `Pasif`), Sıcaklık Puanı (0–100), Bütçe alanı, Proje etiketi ve Açıklama alanı.
* **Sesli / Metin Hızlı Giriş:**
  * Mobil ve web üzerinden ses kaydı alma veya metin yazma.
  * Ses kaydının transkripte çevrilmesi ve LLM ile yapılandırılmış alanlara dönüştürülmesi.
  * Mevcut müşteriyi bulma veya yeni müşteri oluşturma; geçmiş açıklama ile yeni görüşme özetini birleştirme.
* **Görev & Yarın Yapılacaklar / Takvim:**
  * Görüşmeden çıkan arama/dönüş tarih-saat bilgisinden otomatik görev/hatırlatıcı üretme.
  * "Yarın Yapılacaklar" listesi (kim, hangi numara, saat kaçta, hangi proje/konu için aranacak).
* **Temel Liste & Filtreleme:** Sıcaklığa, puana, projeye ve arama tarihine göre listeleme ve arama.

### Faz 2 — Proje Yönetimi, Sesli Proje Özeti, Görseller ve Klasik Portföy/Arayış
**Hedef:** Proje satış süreçlerini hızlandırmak ve klasik gayrimenkulde arayış + portföy kayıtlarını bir araya getirmek.

* **Proje Modülü:**
  * Proje kartları ve kategori/etiket sistemi (ör. *Cuse 1070*, *İncek Royal*, *İncek Zirve* vb.).
  * Proje sayfasında sesli proje anlatımı ile otomatik yapılandırılmış proje bilgisi ve müşteriye gönderilebilir hazır açıklama/sunum metni üretimi (kopyala / paylaş).
  * Proje görselleri yükleme, sıralama ve proje kartıyla ilişkilendirme.
* **Klasik Gayrimenkul — Arayış & Hazır Portföy:**
  * Arayış kayıt ekranı ve kriter alanları (bölge, bütçe, m², oda, kullanım/tapu, notlar).
  * Hazır Portföy kayıt ekranı ve mülk detayları/görselleri.
  * Müşteri kartlarıyla arayış ve portföy kayıtlarının ilişkilendirilmesi.

### Faz 3 — Akıllı Eşleştirme (Matching), Rehber Aktarımı ve WhatsApp Yorum Agent'ı
**Hedef:** Veri girişini manuel formlardan çıkarıp rehber ve WhatsApp akışlarıyla beslemek; arayış-portföy eşleştirmesini otomatikleştirmek.

* **Eşleştirme (Matching) Motoru:**
  * Arayışlar ile hazır portföyler arasında kriter bazlı + semantik eşleştirme ve uygunluk skoru.
  * Kişi/isim, müşteri, danışman ve bölge bazlı filtreleme ve eşleşme öneri listesi.
* **Rehber Aktarımı:** Telefon rehberinden toplu kişi/numara içe aktarma (CSV / vCard / mobil rehber izni ile), yinelenen kayıt tespiti ve tek tıkla müşteri/aday havuzuna alma.
* **WhatsApp Entegrasyonu & Yorum Agent'ı:**
  * WhatsApp mesaj/sohbet verilerinin sisteme alınması.
  * **WhatsApp Yorum Agent'ı:** Mesaj geçmişini analiz edip müşteri kartına ayrı bir "AI Yorumu / Sinyal Özeti" ekleme (ilgi seviyesi değişimi, bütçe güncellemesi, itiraz/beklenti tespiti).

### Faz 4 — Çok Kiracılı SaaS Altyapısı ve Emlakçılar Arası Ortak Veri/Portföy Kümesi
**Hedef:** Sistemin platform sahibince yönetilen, diğer emlakçılardan veri alabilen ve ortak portföy/eşleştirme havuzu sunan çok kiracılı bir SaaS ürününe dönüşmesi.

* **Multi-Tenant SaaS Mimari:** Kiracı (Tenant) izolasyonu, ofis/ekip yönetimi, kullanıcı yetkileri (RBAC), abonelik/kota/kullanım takibi ve platform yöneticisi (Super Admin) paneli.
* **Ortak Küme (Shared Pool) & Görünürlük Kuralları:**
  * Emlakçıların portföy (ve istenirse seçili arayış/talep) verilerini ortak havuza açabilmesi.
  * Görünürlük seviyeleri:
    * **Özel (`PRIVATE`):** Sadece kendi ofisinde görünür.
    * **Ortak Havuz — İletişim Gizli (`POOL_MASKED`):** Mülk/arayış detayları ve eşleşme görünür; iletişim/müşteri bilgisi paylaşım kuralına göre maskelenir veya talep/onay ile açılır.
    * **Ortak Havuz — Açık (`POOL_OPEN`):** Tanımlı ortak ağda doğrudan görünür.
* **Çapraz Eşleştirme & İşbirliği:** Farklı ofislerin portföy ve arayışları arasında eşleşme bildirimleri, ortak sunum/paylaşım akışları ve kaynak/komisyon/paylaşım notları.

### Faz 5 — Otonom Operasyon, Analitik, Bildirimler ve Dış Ekosistem
**Hedef:** Ölçeklenebilirlik, proaktif hatırlatmalar, performans analitiği ve harici sistemlerle entegrasyon.

* **Proaktif Asistan & Bildirimler:**
  * Günlük sabah brifingi (bugünkü aramalar, soğumaya yüz tutan sıcak müşteriler, yeni eşleşmeler).
  * Push bildirim / hatırlatma akışları ve takvim senkronizasyonu.
* **Analitik & Raporlama:** Danışman bazlı dönüşüm oranları, proje bazlı talep yoğunluğu, ortalama kapanış/takip süresi, ortak havuz katkı ve eşleşme metrikleri.
* **Dış Entegrasyonlar & Veri Taşınabilirliği:** Excel / CSV içe-dışa aktarım, webhook'lar, harita/bölge servisleri ve gelişmiş rol/denetim (`Audit Log`) kayıtları.

---

## 4. Çekirdek Veri Modeli (Kavramsal)

| Varlık | Temel Alanlar | İlişkiler |
|---|---|---|
| **Tenant** (Ofis/Kiracı) | `id`, `name`, `plan`, `pool_policy`, `status` | Users, Customers, Projects, Listings, Inquiries |
| **User** (Kullanıcı) | `id`, `tenant_id`, `name`, `phone`, `role` | Tasks, Interactions |
| **Customer** (Müşteri) | `id`, `tenant_id`, `full_name`, `phone`, `temperature` (`COLD`/`WARM`/`HOT`/`POSITIVE`/`PASSIVE`), `heat_score` (0–100), `budget_min`, `budget_max`, `currency`, `notes_summary`, `ai_comment` | Interactions, Tasks, Projects, Inquiries |
| **Interaction** (Görüşme/Not) | `id`, `customer_id`, `source` (`VOICE`/`TEXT`/`WHATSAPP`/`CALL`), `raw_transcript`, `structured_summary`, `extracted_follow_up_at`, `created_at` | Customer |
| **Task** (Görev/Takvim) | `id`, `tenant_id`, `user_id`, `customer_id`, `title`, `due_at`, `status`, `reminder_type` | Customer, User |
| **Project** (Proje) | `id`, `tenant_id`, `name`, `code_or_tag`, `location`, `details_structured`, `pitch_text`, `status` | ProjectMedia, Customers |
| **ProjectMedia** (Proje Görseli) | `id`, `project_id`, `url`, `caption`, `sort_order` | Project |
| **Inquiry** (Arayış) | `id`, `tenant_id`, `customer_id`, `district`, `budget_min`, `budget_max`, `sqm_min`, `rooms`, `sharing_scope` (`PRIVATE`/`POOL_MASKED`/`POOL_OPEN`), `notes` | Customer, Matches |
| **Listing** (Hazır Portföy) | `id`, `tenant_id`, `owner_user_id`, `title`, `district`, `price`, `sqm`, `rooms`, `sharing_scope`, `status` | ListingMedia, Matches |
| **Match** (Eşleştirme) | `id`, `inquiry_id`, `listing_id`, `score` (0–100), `match_reasons`, `status` | Inquiry, Listing |

---

## 5. Yapay Zeka (AI) Pipeline ve Güvenlik Kuralları

### 5.1. Ses & Metin İşleme Akışı
```text
Ses kaydı -> STT -> Metin normalizasyonu -> LLM ile JSON şemasına dönüştürme
```
LLM çıktısı şu alanları içerir: `customer_match_hints`, `temperature_delta`, `heat_score`, `budget`, `project_tags`, `summary_addition`, `follow_up_task`.

* **Eski Notu Koruma:** Mevcut açıklama alanı tamamen silinmez; tarih/kaynak etiketli temiz özet cümlelerle güncellenir/genişletilir.

### 5.2. Sıcaklık ve Puanlama Mantığı
* Etiket (`Soğuk`, `Ilık`, `Sıcak`, `Olumlu`, `Pasif`) ile sayısal puan (0–100) birlikte tutulur.
* Görüşme olumlu ilerlediğinde, bütçe netleştiğinde veya randevu/geri arama planlandığında puan **artar**; uzun süre dönüş alınmadığında veya olumsuz/pasif sinyallerde **düşer**.

### 5.3. WhatsApp Yorum Agent'ı
* Yalnızca ilgili müşteri/kişi bağlamında çalışır.
* Ürettiği çıktıyı ayrı bir yorum/analiz alanı olarak kaydeder; böylece danışman notu ile yapay zeka yorumu birbirine karışmaz.

### 5.4. Veri Güvenliği, İzin ve KVKK
* Ses kayıtları, rehber verileri ve WhatsApp mesajları hassas kişisel veri içerir; aktarım ve depolamada şifreleme, erişim yetkisi (RBAC) ve silme/saklama politikaları uygulanır.
* Ortak havuzda (`Shared Pool`) veri paylaşımı açık kurala/onaya dayanır.
* Yanlış eşleşme veya halüsinasyon riskine karşı AI çıktıları **"öneri/taslak"** niteliğinde sunulur.
