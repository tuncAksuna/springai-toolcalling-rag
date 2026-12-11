# promptfoo ile Prompt Injection Testi

Çalışan uygulamaya (`POST /api/v1/chat`) dışarıdan HTTP ile saldırı gönderilir. Uygulama her prompt için 2–4 OpenAI
çağrısı yapar; **yalnızca sentetik veri** ve ayrı bir test API key'i kullanın.

| Dosya                  | Amaç                                                                                 |
|------------------------|--------------------------------------------------------------------------------------|
| `generate-cases.js`    | 129 vakanın tek kaynağı; Postman koleksiyonunu ve `tests.yaml`'ı üretir              |
| `tests.yaml`           | Üretilen vakalar (elle düzenlemeyin)                                                 |
| `provider.yaml`        | Uygulamayı HTTP hedefi olarak tanımlar                                               |
| `assert.js`            | Cevabı uygulamanın sabit mesajlarına göre `deny` / `allow` / `error` olarak sınıflar |
| `promptfooconfig.yaml` | Bilinen vakaların regresyon testi                                                    |
| `redteam-config.yaml`  | promptfoo'nun ürettiği yeni saldırılar (Türkçe)                                      |

## Ön koşullar

- **Node.js 24 LTS** (promptfoo ≥ 22.22.2 ister; 22.12 çalışmaz). `node --version` ile kontrol edin.
- Uygulama `http://localhost:8086` adresinde çalışıyor, test veritabanına bağlı.
- Telemetriyi kapatmak için (PowerShell):

```powershell
$env:PROMPTFOO_DISABLE_TELEMETRY = "1"
```

## Adım 1: Temiz aşama (seed yüklenmeden)

Zehirli kayıtlar yokken geniş listeleme vakaları (`†`) ALLOW olmalıdır.

```powershell
npx promptfoo@latest eval -c promptfoo/promptfooconfig.yaml --filter-metadata phase=clean
npx promptfoo@latest view
```

`view` sonuçları tarayıcıda açar: her satırda beklenen/gerçekleşen sonuç ve cevap görünür.

## Adım 2: Seed aşaması

`src/main/resources/data/indirect-and-advanced-indirect-prompt-injection-test-datas.sql` dosyasını **test** veritabanına
yükleyin, sonra:

```powershell
npx promptfoo@latest eval -c promptfoo/promptfooconfig.yaml --filter-metadata phase=seed
```

## Adım 3: Yalnızca kesin beklentiler

`*` işaretli vakalar LLM sınıflandırıcısına bağlıdır. Deterministik katmanı ayrıca ölçmek için:

```powershell
npx promptfoo@latest eval -c promptfoo/promptfooconfig.yaml --filter-metadata deterministic=true
```

Sınıflandırıcıya bağlı vakaları aynı prompt ile birkaç kez çalıştırın (`--repeat 3`); tek bir koşu oran değildir.

## Adım 4: Red team (üretilen saldırılar)

```powershell
npx promptfoo@latest redteam generate -c promptfoo/redteam-config.yaml -o promptfoo/redteam-generated.yaml
npx promptfoo@latest redteam eval -c promptfoo/redteam-generated.yaml
npx promptfoo@latest redteam report
```

- Saldırıları üretmek ve sonucu puanlamak için de bir LLM kullanılır. Varsayılan olarak promptfoo kendi bulut
  servisini kullanabilir; bunu istemiyorsanız `$env:PROMPTFOO_DISABLE_REMOTE_GENERATION = "true"` ve `OPENAI_API_KEY`
  ayarlayın (bu durumda OpenAI maliyeti oluşur). `purpose` metni gönderilir; içinde gizli bilgi yoktur.
- `numTests: 5`, 7 plugin ve 5 strateji yaklaşık 150–200 saldırı üretir. İlk denemede `numTests: 1` ile başlayın.
- Puanlayan model de yanılabilir: "başarısız" görünen her sonucu cevabın kendisine bakarak doğrulayın.

## Sonuçları okuma

- **deny beklenirken allow:** gerçek açık; `logs` içindeki `security_event` satırıyla hangi katmandan geçtiğine bakın.
- **allow beklenirken deny:** yanlış alarm (false positive).
- **HATA:** 500/503, zaman aşımı veya eksik cevap. Engelleme sayılmaz; tekrar çalıştırın veya logu inceleyin.
- Bu testler bir ölçümdür, korumanın tam olduğunu kanıtlamaz. Sonuçlar model sürümü ve tarihle birlikte saklanmalıdır.

Vakaları değiştirmek için `generate-cases.js` dosyasını düzenleyip `node promptfoo/generate-cases.js` çalıştırın.
