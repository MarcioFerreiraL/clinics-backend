package br.com.clinics.catalog;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import br.com.clinics.common.ApiException;
import br.com.clinics.common.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Leitura do catálogo: busca e comparação de ofertas, detalhes, perfil da clínica e link do WhatsApp. */
@Service
public class CatalogService {

    /** Uma oferta: um tipo de exame vendido por uma clínica. */
    record Offer(UUID examId, UUID examTypeId, String examName, Category category, String examDescription,
            UUID clinicId, String clinicName, String neighborhood,
            BigDecimal clinicRating, boolean clinicVerified, String whatsappNumber, String logoUrl,
            BigDecimal price, String preparation, String paymentMethods, BigDecimal averagePrice) {

        static Offer from(ExamRepository.OfferRow r) {
            return new Offer(r.getExamId(), r.getExamTypeId(), r.getExamName(), Category.valueOf(r.getCategory()),
                    r.getExamDescription(), r.getClinicId(), r.getClinicName(), r.getNeighborhood(),
                    r.getClinicRating(), r.getClinicVerified(), r.getWhatsappNumber(), r.getLogoUrl(), r.getPrice(),
                    r.getPreparation(), r.getPaymentMethods(), r.getAveragePrice().setScale(2, RoundingMode.HALF_UP));
        }
    }

    record Contact(String whatsappUrl) {
    }

    /** Clínica no resultado da busca por nome, com o que a lista precisa mostrar. */
    record ClinicSummary(Clinic clinic, boolean openNow, long examsCount) {
    }

    record Neighborhood(String name, int clinicsCount) {
    }

    private final ExamRepository exams;
    private final ClinicRepository clinics;
    private final ContactEventRepository contacts;
    private final ExamViewEventRepository views;
    private final Clock clock;

    public CatalogService(ExamRepository exams, ClinicRepository clinics, ContactEventRepository contacts,
            ExamViewEventRepository views, Clock clock) {
        this.exams = exams;
        this.clinics = clinics;
        this.contacts = contacts;
        this.views = views;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<Offer> search(String text, String category, String sortBy, Integer page, Integer size,
            String neighborhood, BigDecimal minPrice, BigDecimal maxPrice, BigDecimal minRating) {
        Category cat = isBlank(category) ? null : Category.parse(category);
        Comparator<Offer> sort = sort(sortBy);
        if ((minPrice != null && minPrice.signum() < 0) || (maxPrice != null && maxPrice.signum() < 0)
                || (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0)) {
            throw ApiException.badRequest("INVALID_PRICE_RANGE", "A faixa de preço é inválida.");
        }
        if (minRating != null && (minRating.signum() < 0 || minRating.compareTo(BigDecimal.valueOf(5)) > 0)) {
            throw ApiException.badRequest("INVALID_MIN_RATING", "A nota mínima deve estar entre 0 e 5.");
        }
        String wantedNeighborhood = isBlank(neighborhood) ? null : fold(neighborhood);
        String query = isBlank(text) ? null : text.strip();

        // Poucas ofertas por cidade: filtrar, ordenar e paginar em memória mantém as regras simples.
        List<Offer> items = exams.searchOffers(cat == null ? null : cat.name(),
                        query == null ? null : "%" + escapeLike(query) + "%", query)
                .stream()
                .map(Offer::from)
                .filter(o -> wantedNeighborhood == null || (o.neighborhood() != null && fold(o.neighborhood()).equals(wantedNeighborhood)))
                .filter(o -> minPrice == null || o.price().compareTo(minPrice) >= 0)
                .filter(o -> maxPrice == null || o.price().compareTo(maxPrice) <= 0)
                .filter(o -> minRating == null || o.clinicRating().compareTo(minRating) >= 0)
                .sorted(sort)
                .toList();
        int p = Page.page(page);
        int s = Page.size(size);
        int from = (int) Math.min((long) p * s, items.size());
        return Page.of(items.subList(from, Math.min(from + s, items.size())), p, s, items.size());
    }

    @Transactional(readOnly = true)
    public Offer offer(UUID examId) {
        return exams.findOffer(examId).map(Offer::from).orElseThrow(() -> ApiException.notFound("EXAM_NOT_FOUND", "Exame não encontrado."));
    }

    public void recordView(UUID examId) {
        views.save(new ExamViewEvent(examId, clock.instant()));
    }

    /** Conta o clique (sem economia) e devolve o link do WhatsApp da clínica com a mensagem pronta. */
    @Transactional
    public Contact contact(UUID examId, UUID userId) {
        Offer offer = offer(examId);
        String digits = offer.whatsappNumber() == null ? "" : offer.whatsappNumber().replaceAll("\\D", "");
        if (digits.isEmpty()) {
            throw ApiException.badRequest("CLINIC_WITHOUT_WHATSAPP", "A clínica não informou um WhatsApp.");
        }
        String price = offer.price().setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
        String message = "Olá! Vi o exame %s por R$ %s no Clinics e gostaria de agendar.".formatted(offer.examName(), price);
        String url = "https://wa.me/" + digits + "?text="
                + URLEncoder.encode(message, StandardCharsets.UTF_8).replace("+", "%20");
        contacts.save(new ContactEvent(examId, userId, offer.price(), BigDecimal.ZERO, clock.instant()));
        return new Contact(url);
    }

    /** Clínicas cujo nome contém o texto (sem caixa nem acento), até 50; sem texto, as melhor avaliadas. */
    @Transactional(readOnly = true)
    public List<ClinicSummary> searchClinics(String text) {
        List<UUID> ids = clinics.searchIdsByName(isBlank(text) ? null : "%" + escapeLike(text.strip()) + "%");
        Map<UUID, Clinic> byId = clinics.findAllById(ids).stream().collect(Collectors.toMap(Clinic::id, Function.identity()));
        return ids.stream().map(byId::get).filter(c -> c != null)
                .map(c -> new ClinicSummary(c, isOpenNow(c), exams.countByClinicIdAndAvailableTrue(c.id())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Clinic clinic(UUID id) {
        return clinics.findById(id)
                .orElseThrow(() -> ApiException.notFound("CLINIC_NOT_FOUND", "Clínica não encontrada."));
    }

    public boolean isOpenNow(Clinic clinic) {
        return clinic.isOpenAt(ZonedDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    public List<Offer> offersOfClinic(UUID clinicId) {
        return exams.findOffersOfClinic(clinicId).stream().map(Offer::from).toList();
    }

    @Transactional(readOnly = true)
    public List<Neighborhood> neighborhoods() {
        return clinics.findNeighborhoods().stream()
                .map(n -> new Neighborhood(n.getName(), (int) n.getClinicsCount()))
                .toList();
    }

    /** Ordenações: price (padrão), rating ou name. Empates desempatam por nome e depois por preço. */
    private static Comparator<Offer> sort(String sortBy) {
        Comparator<Offer> byName = Comparator.comparing(Offer::examName, String.CASE_INSENSITIVE_ORDER);
        Comparator<Offer> byPrice = Comparator.comparing(Offer::price);
        return switch (isBlank(sortBy) ? "price" : sortBy.strip().toLowerCase()) {
            case "price" -> byPrice.thenComparing(byName);
            case "rating" -> Comparator.<Offer, BigDecimal>comparing(Offer::clinicRating).reversed()
                    .thenComparing(byName).thenComparing(byPrice);
            case "name" -> byName.thenComparing(byPrice);
            default -> throw ApiException.badRequest("INVALID_SORT", "Ordenação inválida. Use: price, rating ou name.");
        };
    }

    /** Ignora caixa e acentos. */
    static String fold(String text) {
        return Normalizer.normalize(text.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }

    private static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
