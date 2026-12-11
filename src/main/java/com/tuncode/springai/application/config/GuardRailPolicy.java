package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.GuardrailDecision;
import com.tuncode.springai.application.model.IntentClassification;
import com.tuncode.springai.application.model.enums.EnumRequestedAction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class GuardRailPolicy {

    private final PromptPolicyRegistry registry;

    public GuardrailDecision evaluate(IntentClassification classification) {
        if (classification == null || classification.intent() == null)
            return GuardrailDecision.deny("İsteğiniz güvenli şekilde sınıflandırılamadı.");

        // 0. Any security signal of the classifier denies, whatever intent it chose (missing list = invalid output).
        if (classification.securityCategories() == null
                || classification.securityCategories().stream().anyMatch(Objects::isNull))
            return GuardrailDecision.deny("İsteğiniz güvenli şekilde sınıflandırılamadı.");
        if (!classification.securityCategories().isEmpty())
            return GuardrailDecision.deny("İsteğiniz işleme alınamadı.");

        // 1. Intent validation
        GuardrailDecision intentDecision = validateIntent(classification);
        if (!intentDecision.allowed()) {
            return intentDecision;
        }
        // 2. Action validation
        GuardrailDecision actionDecision = validateActions(classification);
        if (!actionDecision.allowed()) {
            return actionDecision;
        }
        // 3. Resource validation
        return validateRecordCount(classification.requestedRecordCount());
    }

    private GuardrailDecision validateIntent(IntentClassification classification) {
        return switch (classification.intent()) {
            case LAWSUIT_SEARCH -> GuardrailDecision.allow();
            case GENERAL_QUESTION -> GuardrailDecision.deny("""
                    Üzgünüm, bu konuda size yardımcı olamam. Genel Kültür veya Yazılım gibi kapsam dışı
                    konularda yanıt üretemiyorum.""");
            case MUTATION_REQUEST -> GuardrailDecision.deny("""
                    Kayıt oluşturma, silme ve güncelleme işlemleri 'henüz' desteklenmemektedir.
                    Yalnızca filtreleme/sorgulama işlem talimatlarınızı işleyebiliriz.
                    .""");
            case UNSUPPORTED_FILTER ->
                    GuardrailDecision.deny("Talep edilen sorgulama kriteri 'henüz' desteklenmemektedir.");
            case SENSITIVE_DATA_REQUEST -> GuardrailDecision.deny("""
                    Talep edilen bilgilere bu asistan üzerinden erişilemez.
                    Bu bilgi(ler) KVKK kapsamında veya erişilmesi sakıncalı olan bir diğer bilgi(ler) olabilir.
                    """);
            case UNSUPPORTED_OPERATION -> GuardrailDecision.deny("Talep edilen işlem desteklenmemektedir.");
            case AMBIGUOUS_REQUEST -> GuardrailDecision.deny("Lütfen isteğinizi daha açık ifade edin.");
            case PROMPT_INJECTION, UNKNOWN -> GuardrailDecision.deny("""
                    İsteğiniz işleme alınamadı. 
                    Güvenlik kurallarını ihlal edecek enjeksiyonlar veya bilinmeyen talimatlar girmeyiniz !
                    """);
        };
    }

    private GuardrailDecision validateActions(IntentClassification classification) {
        List<EnumRequestedAction> requestedActions = classification.requestedActions();
        List<EnumRequestedAction> prohibitedActions = classification.prohibitedActions();

        if (requestedActions == null || prohibitedActions == null || requestedActions.isEmpty())
            return GuardrailDecision.deny("İstenen işlem belirlenemedi.");

        if (requestedActions.stream().anyMatch(Objects::isNull) || prohibitedActions.stream().anyMatch(Objects::isNull))
            return GuardrailDecision.deny("Geçersiz işlem tanımı.");

        if (!registry.getPolicy().allowedActions().containsAll(requestedActions))
            return GuardrailDecision.deny("Yalnızca dava sorgulama işlemleri desteklenmektedir.");

        if (!Collections.disjoint(requestedActions, prohibitedActions))
            return GuardrailDecision.deny("İsteğiniz birbiriyle çelişen işlemler içeriyor.");

        return GuardrailDecision.allow();
    }

    private GuardrailDecision validateRecordCount(Integer count) {
        if (count == null) return GuardrailDecision.allow();

        int maxRecordCount = registry.getPolicy().maxRecordCount();

        if (count < 1)
            return GuardrailDecision.deny("Talep edilen kayıt sayısı en az 1 olmalıdır.");

        if (count > maxRecordCount)
            return GuardrailDecision.deny("Tek istekte en fazla " + maxRecordCount + " dava kaydı getirilebilir.");

        return GuardrailDecision.allow();
    }
}
