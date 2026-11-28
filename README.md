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
| - Eşleştirme (Match) Skorlama  |
+-------------------------------+