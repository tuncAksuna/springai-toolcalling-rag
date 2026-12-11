# Guard ve Interceptor Akışı

Temel prensip: **LLM yorumlar ve önerir, backend doğrular ve çalıştırır.** Her katman bir öncekinin kaçırabileceği şeyi
yakalar; hiçbiri tek başına yeterli değildir.

Çizim: [guard-interceptor.html](guard-interceptor.html)

## Sırayla akış

```text
Kullanıcı prompt'u
 1. InputGuardrailAdvisor          ret -> sabit mesaj, ana model çağrılmaz
 2. AuditAdvisor
 3. OutputGuardrailAdvisor         (şimdi bekler, asıl işi dönüşte: adım 10)
 4. ToolCallingAdvisor             tool döngüsünü yönetir
     5. FinalGenerationAdvisor     ┐ her model turunda çalışır
     6. ModelBudgetAdvisor         ┘ -> LLM tool ve argüman önerir
     7. GuardedToolCallback
         8. QueryPlanValidator -> kayıt rezervasyonu -> PostgreSQL
         9. ToolResultGuardrail
     5-6 tekrar                    -> LLM cevabı üretir (bu turda tool yok)
10. OutputGuardrailAdvisor         cevabı doğrular, metni Java üretir
Kullanıcıya cevap
```

## Hangi guard ne yapar, neden var?

| #  | Guard / interceptor              | Ne zaman                                                      | Ne yapar                                                                                                   | Neden var                                                                  |
|----|----------------------------------|---------------------------------------------------------------|------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------|
| 1  | `InputGuardrailAdvisor`          | İstek başında, bir kez                                        | Aşağıdaki giriş kontrollerini sırayla çalıştırır                                                           | Kötü isteği ana modele ve tool'lara ulaşmadan durdurmak                    |
| 2  | `AuditAdvisor`                   | Giriş kabul edilince                                          | Süreyi ve hata tipini loglar (içerik loglamaz)                                                             | Ne olduğunu veri sızdırmadan izlemek                                       |
| 4  | `ToolCallingAdvisor` (Spring AI) | Model tool istediğinde                                        | Tool'u çalıştırır, sonucu modele geri gönderir                                                             | Tool calling döngüsü                                                       |
| 5  | `FinalGenerationAdvisor`         | Her model çağrısından önce ve sonra                           | Başarılı aramadan sonra tool'ları kaldırır, JSON şeması ister; fazla veya tanımsız tool çağrısını reddeder | Model, tool sonucundaki bir talimata uyup yeni tool çağıramasın            |
| 6  | `ModelBudgetAdvisor`             | Her model çağrısından önce ve sonra (sınıflandırıcılar dahil) | Çağrı sayısı, token ve süre sınırı                                                                         | Sonsuz döngüyü ve kontrolsüz maliyeti önlemek                              |
| 7  | `GuardedToolCallback`            | Her tool çağrısında                                           | Tool'u sayar, istek başına tek başarılı aramaya izin verir, sonucu onaya gönderir                          | Her tool'a aynı kodu yazmamak; kontrolsüz tool çalışmasın                  |
| 8  | `QueryPlanValidator`             | Veritabanından önce                                           | Filtre değerleri, tekrar, çelişki, sayfa boyutu ve derinliği                                               | Model argümanları güvenilmezdir; pahalı veya anlamsız sorgu DB'ye gitmesin |
| 9  | `ToolResultGuardrail`            | DB'den sonra, LLM'den önce                                    | Boyut ve şema kontrolü, yasaklı alan, PII maskeleme, zehirli kaydı karantinaya alma veya sonucu reddetme   | Veritabanındaki metin de saldırı taşıyabilir (indirect prompt injection)   |
| 10 | `OutputGuardrailAdvisor`         | Son cevap gelince                                             | Cevabı onaylı tool sonucuyla karşılaştırır; kullanıcı metnini Java üretir                                  | Model veri uyduramasın veya değiştiremesin                                 |

### 1. adımın içi (giriş kontrolleri)

Ucuz ve deterministik olanlar önce çalışır; biri reddederse sonrakiler çalışmaz.

| Sıra | Kontrol                   | Neden                                                     | LLM çağrısı |
|------|---------------------------|-----------------------------------------------------------|-------------|
| a    | Boyut sınırı              | Dev prompt'u işlemeden elemek                             | Yok         |
| b    | `InputNormalizer`         | Görünmez karakter, homoglif, encoding ile gizlemeyi açmak | Yok         |
| c    | `PromptInjectionDetector` | Bilinen saldırı kalıpları                                 | Yok         |
| d    | `LanguageGate`            | Yalnızca Türkçe kabul etmek                               | Yok         |
| e    | `PiiMasker`               | Kişisel numaralar sağlayıcıya gitmesin (KVKK)             | Yok         |
| f    | Intent classifier         | Kullanıcının ne istediğini anlamak (arama mı, silme mi?)  | Var         |
| g    | `GuardRailPolicy`         | İzin / ret kararını LLM değil Java versin                 | Yok         |

## Yardımcı yapılar

| Yapı                  | Görevi                                                                                                    |
|-----------------------|-----------------------------------------------------------------------------------------------------------|
| `ExecutionBudget`     | İstek başına sayaçlar (model, tool, kayıt, token, süre). Bir kez aşılırsa sonraki çağrılar da engellenir. |
| `ExecutionEvidence`   | İstek başına onaylı tool sonuçları. 10. adım cevabı bununla doğrular.                                     |
| `SensitiveFieldGuard` | Uygulama açılışında çalışır: hassas alan DTO, filtre veya gösterim listesine girerse uygulama açılmaz.    |

## Sınırlar

Bu katmanlar riski azaltır, prompt injection'ı tamamen engellemez. Kimlik doğrulama, yetkilendirme ve tenant izolasyonu
henüz yoktur.
