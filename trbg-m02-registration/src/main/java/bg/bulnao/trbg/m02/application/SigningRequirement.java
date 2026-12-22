package bg.bulnao.trbg.m02.application;

import bg.bulnao.trbg.m01.domain.Person;
import bg.bulnao.trbg.m09.domain.RepresentationMode;
import bg.bulnao.trbg.m09.domain.SigningInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Правило кои представляващи трябва да са подписали декларацията според начина на
 * управление/представляване по ТР. Ръчно добавени представители не са в {@code *Ids}, затова
 * не се броят към изискването, когато има данни от ТР.
 */
final class SigningRequirement {

    enum Verdict { DIRECT, REVIEW, NOT_SATISFIED }

    /** {@code note}: бележка за преглед или съобщение за отказ. */
    record Result(Verdict verdict, Optional<String> note) {}

    private static final String UNKNOWN_WAY = "неизвестен начин на представляване";

    private SigningRequirement() {
    }

    /** Текст над таблицата в UI (spec §2.7). */
    static String hint(SigningInfo info, boolean legalEntity) {
        if (!legalEntity) {
            return "Подпишете декларацията с квалифициран електронен подпис.";
        }
        boolean severally = false;
        boolean jointly = false;
        boolean other = false;
        boolean anyIds = false;
        for (boolean management : new boolean[]{true, false}) {
            List<String> ids = management ? info.managementIds() : info.representationIds();
            RepresentationMode mode = management ? info.managementMode() : info.representationMode();
            int people = management ? info.managementPeople() : info.representationPeople();
            anyIds |= !ids.isEmpty();
            if (!ids.isEmpty() && mode == RepresentationMode.OTHER) {
                other = true;
            }
            if (ids.isEmpty() || mode == RepresentationMode.OTHER || mode == RepresentationMode.UNKNOWN) {
                continue;
            }
            if (mode == RepresentationMode.SEVERALLY || people <= 1) {
                severally = true;
            } else if (mode == RepresentationMode.JOINTLY) {
                jointly = true;
            }
        }
        if (severally) {
            return "Достатъчна е декларация от един от изброените представляващи.";
        }
        if (jointly) {
            return "Необходими са декларации от всички изброени представляващи.";
        }
        String note = info.representationNote();
        String why = other
                ? "В Търговския регистър е вписан друг начин на представляване"
                        + (note != null && !note.isBlank() ? " („" + note + "“)" : "") + "."
                : anyIds
                ? "От данните в Търговския регистър не може да се установи дали представляващите действат заедно или поотделно."
                : "Търговският регистър не е върнал данни за начина на представляване.";
        return why + " Подайте декларация поне от един представляващ. Преди вписването длъжностно лице "
                + "на Сметната палата ще провери дали подписите са достатъчни.";
    }

    static Result evaluate(SigningInfo info, List<Person> representatives, Set<String> signedIds) {
        Result best = null;
        List<String> requirements = new ArrayList<>();
        for (boolean management : new boolean[]{true, false}) {
            List<String> ids = management ? info.managementIds() : info.representationIds();
            if (ids.isEmpty()) {
                continue;
            }
            RepresentationMode mode = management ? info.managementMode() : info.representationMode();
            int people = management ? info.managementPeople() : info.representationPeople();
            String modeNote = management ? null : info.representationNote();
            Result r = evaluateList(mode, people, ids, modeNote, signedIds);
            if (r != null) {
                if (best == null || (r.verdict() == Verdict.DIRECT && best.verdict() != Verdict.DIRECT)) {
                    best = r;
                }
            } else {
                requirements.add(requirement(mode, people, ids, representatives));
            }
        }
        if (best != null) {
            return best;
        }
        if (requirements.isEmpty()) {
            // няма данни от ТР — всеки подпис на вписан представител отива за преглед
            boolean signed = representatives.stream().anyMatch(p -> signedIds.contains(p.identifier()));
            return signed ? new Result(Verdict.REVIEW, Optional.of(UNKNOWN_WAY))
                    : new Result(Verdict.NOT_SATISFIED,
                            Optional.of("Необходима е декларация от поне един представляващ"));
        }
        return new Result(Verdict.NOT_SATISFIED, Optional.of(String.join("; или ", requirements)));
    }

    /** Резултат за един списък или {@code null}, ако изискването не е покрито. */
    private static Result evaluateList(RepresentationMode mode, int people, List<String> ids, String modeNote,
                                       Set<String> signedIds) {
        long eligible = ids.stream().filter(signedIds::contains).count();
        boolean reviewOnly = mode == RepresentationMode.OTHER || mode == RepresentationMode.UNKNOWN;
        if (!reviewOnly && (mode == RepresentationMode.SEVERALLY || people <= 1)) {
            return eligible >= 1 ? new Result(Verdict.DIRECT, Optional.empty()) : null;
        }
        return switch (mode) {
            case JOINTLY -> {
                if (eligible < ids.size()) {
                    yield null;
                }
                int unidentified = people - ids.size();
                yield unidentified <= 0 ? new Result(Verdict.DIRECT, Optional.empty())
                        : new Result(Verdict.REVIEW, Optional.of(unidentified + " лица без ЕГН/ЛНЧ не са подписали"));
            }
            case OTHER -> eligible < 1 ? null : new Result(Verdict.REVIEW, Optional.of(
                    "вписан друг начин на представляване"
                            + (modeNote != null && !modeNote.isBlank() ? " (" + modeNote + ")" : "")));
            default -> eligible < 1 ? null : new Result(Verdict.REVIEW, Optional.of(UNKNOWN_WAY));
        };
    }

    private static String requirement(RepresentationMode mode, int people, List<String> ids,
                                      List<Person> representatives) {
        String names = ids.stream().map(id -> representatives.stream()
                        .filter(p -> id.equals(p.identifier())).map(Person::fullName).findFirst().orElse(id))
                .collect(Collectors.joining(", "));
        return mode == RepresentationMode.JOINTLY && people > 1
                ? "Необходими са декларации от всички: " + names
                : "Необходима е декларация от поне един от: " + names;
    }
}
