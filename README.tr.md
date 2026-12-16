# E-commerce Backend API

[![CI](https://github.com/doguscanavci/ecommerce-website-project-backend/actions/workflows/ci.yml/badge.svg)](https://github.com/doguscanavci/ecommerce-website-project-backend/actions/workflows/ci.yml)

Bir e-ticaret sitesi için Spring Boot REST API'si: kimlik doğrulama, ürün kataloğu, kayıtlı adresler ve kartlar, sipariş oluşturma. Workintech Full-Stack Bootcamp bitirme projesinin backend'i olarak geliştirildi.

[English](README.md) | Türkçe

## Canlı demo

- Frontend: https://e-commerce-website-project-kappa.vercel.app
- API: https://ecommerce-website-project-backend.onrender.com
- Frontend reposu: https://github.com/doguscanavci/ecommerce-website-project-frontend

API, Render'ın ücretsiz katmanında çalışır ve boşta kalınca uykuya geçebilir; bu yüzden bir süre istek gelmedikten sonraki ilk istek yavaş olabilir.

## Özellikler

- JWT ile kimlik doğrulama (kayıt, giriş, token yenileme)
- Kullanıcı başına kayıtlı adresler ve kartlar (kartın yalnızca son 4 hanesi saklanır)
- Filtreleme, sıralama ve sayfalama destekli kategoriler ve ürünler
- Sipariş oluşturma: toplam tutar sunucuda hesaplanır, stok kilitlenir; böylece eşzamanlı siparişler stoktan fazla satış yapamaz
- Flyway migration'larıyla yönetilen veritabanı şeması
- Her push ve pull request'te GitHub Actions ile çalışan birim ve entegrasyon testleri (Testcontainers)
- Docker imajı ve Docker Compose kurulumu (veritabanı, backend, frontend)

## Teknoloji yığını

| Alan | Teknoloji |
|---|---|
| Dil | Java 17 |
| Framework | Spring Boot 3.3.4 |
| Güvenlik | Spring Security 6.3.3, JJWT 0.12.6 (HS256) |
| Kalıcılık | Spring Data JPA, Hibernate 6.5.3 |
| Veritabanı | PostgreSQL (Docker Compose ve testler 17 kullanır) |
| Migration'lar | Flyway 10.10.0 |
| Derleme | Maven Wrapper (`mvnw`), Lombok |
| Test | JUnit 5, Mockito, AssertJ, Testcontainers 1.21.4 |
| Container'lar | Docker, Docker Compose |
| CI | GitHub Actions |

## Mimari

Kod katmanlı bir yapıyı izler: **controller → service → repository → entity**. Controller'lar yalnızca HTTP isteklerini service çağrılarına yönlendirir; iş kuralları (fiyatlandırma, stok, sahiplik kontrolleri) service katmanındadır.

```
src/main/java/com/bandage/ecommerce/
├── config/          SecurityConfig (security chain, CORS), DataSeeder, ProductSeeder
├── controller/      Address, Auth, Category, CreditCard, Order, Product, Role
├── service/         Address, Auth, Category, CreditCard, Order, Product, Role
├── repository/      Spring Data JPA repositories
├── entity/          User, Role, Store, Address, CreditCard, Order, OrderItem,
│                    Product, ProductImage, Category
├── dto/
│   ├── request/     Request bodies (validated with Jakarta Bean Validation)
│   └── response/    Response bodies
├── security/        JwtUtil, JwtAuthFilter, CustomUserDetailsService,
│                    UserPrincipal, RestAuthenticationEntryPoint
└── exception/       ApiException, GlobalExceptionHandler

src/main/resources/
├── application.properties
├── db/migration/    Flyway migrations (V1–V4)
└── seed-data/       seed-data.json (initial categories and products)
```

- DTO alan adları, frontend'in API sözleşmesine uymak için **snake_case**'tir (örneğin `role_id`, `card_last4`, `order_date`).
- Tüm hata yanıtlarının gövdesi aynıdır: `{"message": "...", "status": 400}`. Beklenmeyen hatalar genel bir mesajla `500` döner; iç ayrıntılar gösterilmez.

## API referansı

Kimlik doğrulama gerektiren endpoint'ler `Authorization` header'ında, `Bearer <token>` biçiminde ya da ham token olarak bir JWT bekler. Token yoksa veya geçersizse `401` döner.

### Kimlik doğrulama ve referans verileri

| Metot | Yol | Auth | Açıklama |
|---|---|---|---|
| POST | `/signup` | Hayır | Gövde `{name, email, password, role_id, store?}`. `201 {message}` döner. `store` rolü `store` bilgilerini ister. Zaten kayıtlı bir e-posta `409` döner. Admin rolüyle kayıt `400` "Bu rol ile kayıt olunamaz" döner. |
| POST | `/login` | Hayır | Gövde `{email, password}`. `{token, name, email, role_id}` döner. Hatalı giriş bilgileri `401` döner. |
| GET | `/verify` | Evet | Geçerli kullanıcı için yeni bir `{token, name, email, role_id}` döner. |
| GET | `/roles` | Hayır | Kayıtta seçilebilecek roller (`customer`, `store`). Admin rolü listelenmez. |
| GET | `/categories` | Hayır | `[{id, title, img, gender, rating, code}]` |

### Ürünler

| Metot | Yol | Auth | Açıklama |
|---|---|---|---|
| GET | `/products` | Hayır | Sorgu parametreleri: `category` (kategori id'si), `filter` (ürün adında arama), `sort` (`price` veya `rating`, `:asc` ya da `:desc` ile; varsayılan en çok satandan başlar), `limit` (varsayılan 25, en fazla 100; daha büyük değerler sessizce 100'e düşürülür), `offset`. `{products, total}` döner. |
| GET | `/products/{id}` | Hayır | Tek bir ürün. Bilinmeyen id `404` döner. |

### Adresler

| Metot | Yol | Auth | Açıklama |
|---|---|---|---|
| GET | `/user/address` | Evet | Geçerli kullanıcının adresleri. |
| POST | `/user/address` | Evet | Gövde `{title, name, surname, phone, city, district, neighborhood, address?}`. `201` döner. |
| PUT | `/user/address` | Evet | Aynı gövde ve ek olarak `id` (id yolda değil, gövdede gönderilir). |
| DELETE | `/user/address/{id}` | Evet | `{message}` döner. |

Var olmayan bir adres ile başka bir kullanıcıya ait adres aynı `404`'ü döner; böylece adres id'leri yoklanamaz.

### Kartlar

| Metot | Yol | Auth | Açıklama |
|---|---|---|---|
| GET | `/user/card` | Evet | `[{id, card_last4, expire_month, expire_year, name_on_card}]` |
| POST | `/user/card` | Evet | Gövde `{card_no, expire_month, expire_year, name_on_card}`. `card_no` 16 haneli olmalıdır; yalnızca son 4 hanesi saklanır. `201` döner. |
| PUT | `/user/card` | Evet | Aynı gövde ve ek olarak `id`. `card_no` boşsa veya gönderilmezse saklı son 4 hane korunur. |
| DELETE | `/user/card/{id}` | Evet | `{message}` döner. |

Doğrulama: `expire_month` 1–12, `expire_year` 2000–2100; geçmişte kalmış bir son kullanma tarihi `400` döner. Var olmayan bir kart ile başka bir kullanıcıya ait kart aynı `404`'ü döner.

### Siparişler

| Metot | Yol | Auth | Açıklama |
|---|---|---|---|
| GET | `/order` | Evet | Geçerli kullanıcının siparişleri, en yeniden eskiye: `{id, order_date, card_last4, card_name, card_expire_month, card_expire_year, price, products}`. `order_date` UTC'de ISO-8601 biçimindedir. |
| POST | `/order` | Evet | Gövde `{address_id, card_id, card_ccv, products: [{product_id, count, detail?}]}`. Oluşturulan siparişle birlikte `201` döner. |

`POST /order` nasıl çalışır:

- Adres ve kayıtlı kart geçerli kullanıcıya ait olmalıdır; aksi halde `404` ("Adres bulunamadı" / "Kart bulunamadı").
- Kartın son kullanma tarihi kontrol edilir; süresi geçmiş kart `400` döner.
- `card_ccv` 3 veya 4 haneli olmalıdır. Yalnızca biçimi kontrol edilir; hiçbir zaman saklanmaz ve log'lanmaz.
- Kartın saklı değerleri (son 4 hane, ad, son kullanma tarihi) siparişe kopyalanır.
- Toplam tutar sunucuda hesaplanır: birim fiyat × adet toplamı, ara toplam 150'nin altındaysa 29.99 kargo eklenir. İstemcinin gönderdiği `price` yok sayılır.
- Sipariş edilen ürünler, stok kontrol edilip düşürülmeden önce `SELECT ... FOR UPDATE` ile (id sırasıyla) kilitlenir; böylece eşzamanlı siparişler mevcut stoktan fazlasını satamaz. Yetersiz stok `409` döner.
- Birim fiyatlar her sipariş kalemine kaydedilir; böylece sonraki fiyat değişiklikleri geçmiş siparişleri etkilemez.

## Başlarken

### Gereksinimler

- Docker ve Docker Compose (Compose kurulumu ve entegrasyon testlerini çalıştırmak için)
- Java 17 (Docker olmadan çalıştırmak veya derlemek için)

### Yapılandırma

Örnek dosyayı kopyalayın ve kendi değerlerinizi girin:

```bash
cp .env.example .env
```

Windows PowerShell'de:

```powershell
Copy-Item .env.example .env
```

`APP_JWT_SECRET` için rastgele bir değer üretmek için:

```bash
openssl rand -base64 48
```

| Değişken | Amaç |
|---|---|
| `POSTGRES_DB` | Veritabanı adı |
| `POSTGRES_USER` | Veritabanı kullanıcısı |
| `POSTGRES_PASSWORD` | Veritabanı parolası (Docker Compose için zorunlu) |
| `APP_JWT_SECRET` | HS256 imzalama anahtarı; en az 32 bayt olmalıdır, aksi halde uygulama başlamaz (Docker Compose için zorunlu) |
| `APP_CORS_ALLOWED_ORIGINS` | İzin verilen frontend origin'lerinin virgülle ayrılmış listesi (varsayılan: `http://localhost:5173,http://localhost:3000`) |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Uygulama yerel varsayılanı (`localhost:5433`) kullanmadığında veritabanı bağlantısı. Docker Compose bunları `backend` servisi için `POSTGRES_*` değerlerinden ayarlar; barındırma platformunda kendiniz ayarlayın. |
| `SPRING_JPA_SHOW_SQL` | Varsayılan `false`. SQL ifadelerini log'lamak için `true` yapın. |

`.env` dosyası Git ve Docker build tarafından yok sayılır. Gerçek değerleri asla commit etmeyin.

### Docker Compose ile çalıştırma

```bash
docker compose up --build
```

| Servis | URL / port |
|---|---|
| `backend` | http://localhost:8080 |
| `frontend` | http://localhost:3000 (frontend reposunun `main` dalından derlenir) |
| `db` | `localhost:5433` üzerinde PostgreSQL 17 |

Compose proje adı `bandage` olduğu için veritabanı volume'u `bandage_pgdata` adıyla oluşturulur. Farklı bir Compose proje adıyla oluşturulmuş bir volume'da saklanan yerel veritabanı otomatik olarak taşınmaz; bu yüzden yerel veritabanı ilk çalıştırmada boş başlar.

### Backend'i Docker olmadan yerelde çalıştırma

Varsayılan datasource `jdbc:postgresql://localhost:5433/${POSTGRES_DB}`'dir ve Compose veritabanıyla eşleşir. Yalnızca veritabanını, ardından uygulamayı başlatın:

```bash
docker compose up -d db
./mvnw spring-boot:run
```

Yerelde `.env` içindeki değerler otomatik olarak yüklenir (`spring.config.import=optional:file:.env[.properties]`).

## Veritabanı ve migration'lar

Şema Flyway ile yönetilir (`src/main/resources/db/migration`). Hibernate şemayı yalnızca doğrular (`ddl-auto=validate`); hiçbir zaman değiştirmez.

| Migration | Ne yapar |
|---|---|
| `V1__baseline` | İlk şema (10 tablo) |
| `V2__timestamps_to_timestamptz` | `orders.order_date` ve `users.created_at` sütunları `timestamp with time zone` olur (mevcut değerler UTC kabul edilir) |
| `V3__card_numbers_to_last4` | Kart numarası sütunları `card_last4` olur (yalnızca son 4 hane). Geri döndürülemez: diğer haneler silinir. |
| `V4__enable_row_level_security` | Uygulama tablolarında row level security'yi açar (policy olmadan); bu, Supabase'in herkese açık API rollerini engeller. Backend tablo sahibi olarak bağlandığı için etkilenmez. |

Uygulanmış bir migration'ı asla düzenlemeyin; bunun yerine yeni bir `V<n>` dosyası ekleyin.

**Supabase notu:** V4, `flyway_schema_history` tablosunu değiştirmez; çünkü Flyway bu tabloyu başka bir bağlantıda açık tutar ve migration kilitlenirdi (deadlock). V4 çalıştıktan sonra bu tablo için RLS'i Supabase'de bir kereliğine elle açın, örneğin SQL editöründe:

```sql
ALTER TABLE public.flyway_schema_history ENABLE ROW LEVEL SECURITY;
```

Başlangıçta yüklenen veriler:

- `DataSeeder`, eksikse `customer`, `store` ve `admin` rollerini oluşturur.
- `ProductSeeder`, henüz hiç kategori yoksa kategorileri ve ürünleri `seed-data/seed-data.json` dosyasından yükler. Atlamak için `app.seed.products=false` ayarlayın (testler bunu yapar).

## Güvenlik

- Durumsuz (stateless) JWT kimlik doğrulaması (HS256, 7 gün geçerli); imza ve son kullanma süresi her istekte doğrulanır.
- Parolalar BCrypt ile hash'lenir.
- CORS yalnızca `APP_CORS_ALLOWED_ORIGINS` içindeki origin'lere izin verir.
- Kullanıcılar yalnızca kendi adreslerini, kartlarını ve siparişlerini okuyabilir ve değiştirebilir; diğer kullanıcıların kayıtları `404` döner.
- Kart numarasının yalnızca son 4 hanesi saklanır; CVV hiçbir zaman saklanmaz.
- Sipariş toplamları sunucuda hesaplanır.
- Stok güncellemeleri satır kilitleriyle korunur.
- Veritabanı tablolarında row level security açıktır (V4).

## Testler

```bash
./mvnw -B verify
```

Docker çalışıyor olmalıdır: entegrasyon testleri Testcontainers ile bir PostgreSQL 17 container'ı başlatır ve hiçbir zaman `.env` içindeki veritabanına bağlanmaz.

Test paketinde 86 test var:

| Test sınıfı | Test | Tür |
|---|---|---|
| `ApplicationStartupIntegrationTest` | 1 | Entegrasyon: tüm migration'ları uygular ve şemayı doğrular |
| `OrderConcurrencyIntegrationTest` | 2 | Entegrasyon: eşzamanlı siparişler asla stoktan fazla satış yapmaz |
| `OrderServiceTest` | 16 | Birim (Mockito): fiyatlandırma, kargo, stok, sahiplik, son kullanma tarihi |
| `CreditCardServiceTest` | 15 | Birim (Mockito): son 4 hane, güncelleme kuralları, sahiplik |
| `AddressServiceTest` | 2 | Birim (Mockito): sahiplik |
| `AuthServiceTest` | 2 | Birim (Mockito): kayıt, admin rolünün engellenmesi |
| `RoleServiceTest` | 1 | Birim (Mockito): admin rolü listelenmez |
| `ProductServiceTest` | 7 | Birim: sayfa boyutu sınırı |
| `RequestValidationTest` | 32 | İstek DTO doğrulaması |
| `JwtUtilTest` | 8 | Token oluşturma ve doğrulama |

### Sürekli entegrasyon

`.github/workflows/ci.yml`, `main`'e yapılan her push ve pull request'te çalışır: JDK 17'yi (Temurin, Maven önbelleği) kurar ve `./mvnw -B verify` komutunu çalıştırır. Testler başarısız olursa Surefire raporları build artifact'i olarak yüklenir. Hiçbir secret gerekmez.

## Dağıtım

`Dockerfile` uygulamayı iki aşamada derler: bir JDK 17 imajı jar'ı derler, bir JRE 17 imajı da onu root olmayan bir kullanıcıyla 8080 portunda çalıştırır; JVM heap boyutu container'ın bellek sınırına göre ayarlanır (`-XX:MaxRAMPercentage=75.0`).

- **API:** Render'da Docker servisi olarak çalışır ve değişiklikler `main`'e merge edildiğinde otomatik olarak deploy edilir.
- **Veritabanı:** Supabase PostgreSQL. Uygulama, Supabase'in transaction pooler'ı üzerinden bağlanır; pooler sunucu tarafı prepared statement'ları sorgular arasında tutmadığı için `application.properties`, JDBC sürücüsünde bunları kapatmak üzere `spring.datasource.hikari.data-source-properties.prepareThreshold=0` ayarlar.
- **Frontend:** Vercel'de yayınlanır.
- **CORS:** Canlı frontend adresi `APP_CORS_ALLOWED_ORIGINS` içinde listelenmelidir; aksi halde tarayıcı isteklerini CORS hatasıyla engeller.

## Bilinen sınırlamalar

- Ödeme simüle edilir: bir ödeme sağlayıcısı yoktur ve CVV yalnızca biçim olarak kontrol edilir.
- Roller yalnızca etikettir; rol tabanlı yetkilendirme yoktur ve kimliği doğrulanmış her kullanıcı aynı yetkilere sahiptir. Admin rolü kayıtta seçilemez.
- Stok kilitlerinin zaman aşımı yoktur. Aynı ürün için gelen çok sayıda eşzamanlı sipariş tek tek işlenir.
- Ürünleri güncelleyen her yeni kod yolu, `POST /order`'da olduğu gibi ürünleri id sırasıyla kilitlemelidir; aksi halde eşzamanlı istekler deadlock'a girebilir.
- V3 migration'ı geri döndürülemez: daha önce saklanan kart numaralarının ilk 12 hanesi kalıcı olarak silindi.
- Kargo kuralı (150'nin altındaki ara toplama 29.99) frontend'de de vardır. Esas alınan backend'in hesabıdır; ikisini senkron tutun.
- Kart son kullanma yılları 2000–2100 ile sınırlıdır.
- Canlı API, Render'ın ücretsiz katmanında boşta kalınca uykuya geçebilir (bkz. [Canlı demo](#canlı-demo)).

## Yol haritası (planlanan)

Bu maddeler planlanmıştır ve henüz uygulanmamıştır:

- `GET /products` ve `GET /categories` için TTL, önbellek invalidation'ı ve önce/sonra ölçümleriyle Redis önbellekleme
- Rol tabanlı yetkilendirme
- Gerçek bir ödeme sağlayıcısı
- Mesajlaşmayla (RabbitMQ veya Kafka) mikroservislere ayırma
- Kubernetes ile dağıtım
- Prometheus ve Grafana ile izleme
- AWS üzerinde dağıtım
