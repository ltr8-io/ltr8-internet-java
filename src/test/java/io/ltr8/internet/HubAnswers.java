package io.ltr8.internet;

import java.lang.reflect.Proxy;
import java.util.Objects;
import java.util.function.IntUnaryOperator;

/**
 * What an entry point answers, as the suite states an answer, and the caller's own refusal of every format, which
 * answers what it is handed.
 *
 * <p>An answer is one of: a value read, as the suite writes it; a text as given or written; nothing, of a quiet read
 * that refuses; true or false, of a check; or a refusal of a kind, its reason or constraint, its index in code points
 * of the text read, its count and its bound. A call that raises anything else is {@link Kind#RAISED}, which agrees with
 * no expected answer.
 */
final class HubAnswers {

    private HubAnswers() {
    }

    enum Kind {
        /** A value read, in the suite's JSON. */
        VALUE,
        /** A text: the text as given, of a read of the text, or the text a write wrote. */
        TEXT,
        /** Nothing, of a quiet read that refuses. */
        NOTHING,
        /** A check that answers true. */
        YES,
        /** A check that answers false. */
        NO,
        /** A refusal of the text's syntax, of a reason and an index or none. */
        SYNTAX,
        /** A refusal for an option or a rule of the format, with a length's count and bound. */
        CONSTRAINT,
        /** A refusal of a value the format cannot write, of a writer's reason and no index. */
        UNWRITABLE,
        /** A refusal for a limit no option moves, of its index or none and its figure. */
        LIMIT,
        /** Anything else: an exception of no kind the reader knows, or a fault of the call itself. */
        RAISED
    }

    /** One answer: {@code value} of a value or a text, {@code name} of a refusal's reason or constraint. */
    record Answer(Kind kind, Object value, String name, Integer index, Long count, Long bound) {

        static final Answer NOTHING = new Answer(Kind.NOTHING, null, null, null, null, null);
        static final Answer YES = new Answer(Kind.YES, null, null, null, null, null);
        static final Answer NO = new Answer(Kind.NO, null, null, null, null, null);

        static Answer value(Object value) {
            return new Answer(Kind.VALUE, value, null, null, null, null);
        }

        static Answer text(String text) {
            return new Answer(Kind.TEXT, text, null, null, null, null);
        }

        static Answer check(boolean answer) {
            return answer ? YES : NO;
        }

        static Answer syntax(String reason, Integer index) {
            return new Answer(Kind.SYNTAX, null, reason, index, null, null);
        }

        static Answer constraint(String constraint, Long count, Long bound) {
            return new Answer(Kind.CONSTRAINT, null, constraint, null, count, bound);
        }

        static Answer limit(String limit, Integer index, Long bound) {
            return new Answer(Kind.LIMIT, null, limit, index, null, bound);
        }

        static Answer unwritable(String reason) {
            return new Answer(Kind.UNWRITABLE, null, reason, null, null, null);
        }

        static Answer raised(String what) {
            return new Answer(Kind.RAISED, what, null, null, null, null);
        }

        boolean refusal() {
            return kind == Kind.SYNTAX || kind == Kind.CONSTRAINT || kind == Kind.UNWRITABLE || kind == Kind.LIMIT;
        }

        /** This answer with its index, a refusal's, converted by {@code units}, which raises where it cannot. */
        Answer at(IntUnaryOperator units) {
            if (index == null) {
                return this;
            }
            try {
                return new Answer(kind, value, name, units.applyAsInt(index), count, bound);
            } catch (RuntimeException e) {
                return raised("the refusal " + name + " at the index " + index + ", which is no index of the text: "
                        + e.getMessage());
            }
        }

        /** This refusal without its index, which a write's refusal of a value is not held to. */
        Answer unindexed() {
            return index == null ? this : new Answer(kind, value, name, null, count, bound);
        }

        @Override
        public String toString() {
            return switch (kind) {
                case VALUE -> "the value " + HubSuite.describe(value);
                case TEXT -> "the text " + HubSuite.describe(value);
                case NOTHING -> "nothing";
                case YES -> "true";
                case NO -> "false";
                case SYNTAX -> "the reason " + name + (index == null ? "" : " at " + index);
                case CONSTRAINT -> "the constraint " + name + (count == null ? "" : " of the count " + count)
                        + (bound == null ? "" : " and the bound " + bound);
                case UNWRITABLE -> "the writer's reason " + name;
                case LIMIT -> "the limit " + name + (index == null ? "" : " at " + index)
                        + (bound == null ? "" : " of the bound " + bound);
                case RAISED -> "a raised " + value;
            };
        }
    }

    /**
     * Where {@code actual} differs from {@code expected}, worded for the report, or null where it is the same: its
     * kind, its value or text, its reason or constraint, its index, its count and its bound, each compared whole, the
     * absent alike.
     */
    static String differs(String entry, Answer expected, Answer actual) {
        boolean same = expected.kind() == actual.kind() && Objects.equals(expected.value(), actual.value())
                && Objects.equals(expected.name(), actual.name()) && Objects.equals(expected.index(), actual.index())
                && Objects.equals(expected.count(), actual.count()) && Objects.equals(expected.bound(), actual.bound());
        return same ? null : entry + " answered " + actual + ", expected " + expected;
    }

    /**
     * What the caller's own refusal answers, to be thrown: the {@link Answer} it makes of the arguments it is handed
     * alone, and of a read's refusal the range it was handed. No stack trace, which the suite does not read.
     */
    static final class Answered extends RuntimeException {

        final transient Answer answer;
        /** The range a read's refusal was handed, or -1 for a write's. */
        final int from;
        final int to;

        Answered(Answer answer, int from, int to) {
            super(null, null, false, false);
            this.answer = answer;
            this.from = from;
            this.to = to;
        }
    }

    /**
     * A caller's refusal of {@code type}, a format's {@code ReadRefusal} or {@code WriteRefusal}: every method answers an
     * {@link Answered} of what it is handed. A read's is handed the text and its range first; a write's is not.
     */
    static <T> T refusal(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "toString":
                    return "the caller's " + type.getSimpleName();
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    break;
            }
            boolean read = args.length >= 3 && args[0] instanceof CharSequence && args[1] instanceof Integer
                    && args[2] instanceof Integer;
            int from = read ? (Integer) args[1] : -1;
            int to = read ? (Integer) args[2] : -1;
            // The arguments after the text, its range and the format.
            int at = method.getName().equals("unwritable") || method.getName().equals("length") && !read ? 1
                    : read ? 4 : 2;
            Answer answer = switch (method.getName()) {
                case "syntax" -> Answer.syntax(((Enum<?>) args[at]).name(), index((Integer) args[at + 1]));
                case "constraint" -> Answer.constraint(((Enum<?>) args[at]).name(), null, null);
                case "bound" -> Answer.constraint(((Enum<?>) args[at]).name(), null, ((Number) args[at + 2]).longValue());
                case "hostBits" -> Answer.constraint(CidrConstraintException.Constraint.ZERO_HOST_BITS.name(), null,
                        null);
                case "length" -> Answer.constraint(((Enum<?>) args[at]).name(), (Long) args[at + 1], (Long) args[at + 2]);
                case "unwritable" -> Answer.unwritable(((Enum<?>) args[at]).name());
                default -> throw new IllegalStateException("fault of the reader: no answer of " + method);
            };
            return new Answered(answer, from, to);
        }));
    }

    /**
     * The answer {@code e} gives, raised by an entry point of a format built with the library's refusal, or of the
     * caller's where {@code caller}: each the other's is a fault, so a pass asked of the other format is seen. A read's
     * index is converted by {@code units}; {@code range} is the range a read was asked, which the caller's refusal must
     * be handed, or null of a write.
     */
    static Answer refused(RuntimeException e, boolean caller, IntUnaryOperator units, int[] range) {
        Entries.Plant plant = e instanceof Entries.Spoiled spoiled ? spoiled.plant : null;
        RuntimeException refusal = e instanceof Entries.Spoiled spoiled ? spoiled.refusal : e;
        Answer answer = own(refusal, caller, range);
        return spoiled(answer, plant).at(units);
    }

    private static Answer own(RuntimeException e, boolean caller, int[] range) {
        if (e instanceof Answered a) {
            if (!caller) {
                return Answer.raised("the caller's refusal, from a format built with the library's");
            }
            if (range != null && (a.from != range[0] || a.to != range[1])) {
                return Answer.raised("the caller's refusal, handed the range [" + a.from + ", " + a.to + ") of a read"
                        + " of [" + range[0] + ", " + range[1] + ")");
            }
            return a.answer;
        }
        Answer answer = library(e);
        if (caller && answer.kind() != Kind.RAISED && !(e instanceof UriTemplateExpansionException)) {
            return Answer.raised("the library's " + e.getClass().getSimpleName() + ", from a format built with the"
                    + " caller's refusal");
        }
        return answer;
    }

    /** What {@code e} holds, the library's refusal or the caller's, of no format: what a plant needs to be seen. */
    static Answer outcome(RuntimeException e) {
        return e instanceof Answered a ? a.answer : library(e);
    }

    /** The library's own refusal, as an answer; any other exception is raised. */
    private static Answer library(RuntimeException e) {
        return switch (e) {
            case InternetAddressSyntaxException x -> Answer.syntax(x.reason().name(), index(x.index()));
            case CidrSyntaxException x -> Answer.syntax(x.reason().name(), index(x.index()));
            case MacAddressSyntaxException x -> Answer.syntax(x.reason().name(), index(x.index()));
            case HostSyntaxException x -> Answer.syntax(x.reason().name(), index(x.index()));
            case MailboxSyntaxException x -> Answer.syntax(x.reason().name(), index(x.index()));
            case IriSyntaxException x -> Answer.syntax(x.reason().name(), index(x.index()));
            case UriTemplateSyntaxException x -> Answer.syntax(x.reason().name(), index(x.index()));
            case HostPortSyntaxException x -> Answer.syntax(x.reason().name(), index(x.index()));
            case PunycodeSyntaxException x -> Answer.syntax(x.reason().name(), index(x.index()));
            case PunycodeLimitException x -> Answer.limit(x.limit().name(), index(x.index()), figure(x.bound()));
            case InternetAddressConstraintException x -> Answer.constraint(x.constraint().name(), null, null);
            case CidrConstraintException x -> Answer.constraint(x.constraint().name(), null, figure(x.bound()));
            case HostPortConstraintException x -> Answer.constraint(x.constraint().name(), null, figure(x.bound()));
            case IriConstraintException x -> Answer.constraint(x.constraint().name(), figure(x.count()),
                    figure(x.bound()));
            case MailboxConstraintException x -> Answer.constraint(x.constraint().name(), figure(x.count()),
                    figure(x.bound()));
            case UriTemplateConstraintException x -> Answer.constraint(x.constraint().name(), figure(x.count()),
                    figure(x.bound()));
            case InternetTextException x -> Answer.unwritable(x.reason().name());
            case UriTemplateExpansionException x -> Answer.unwritable(x.reason().name());
            default -> Answer.raised(e.toString());
        };
    }

    /** An index, which a refusal of no position answers as -1. */
    private static Integer index(int index) {
        return index < 0 ? null : index;
    }

    /** A figure, which a refusal that carries none answers as -1. */
    private static Long figure(long figure) {
        return figure < 0 ? null : figure;
    }

    /** {@code answer} made wrong as {@code plant} says, where one is planted on the entry point that refused. */
    private static Answer spoiled(Answer answer, Entries.Plant plant) {
        if (plant == null || answer.kind() == Kind.RAISED) {
            return answer;
        }
        return switch (plant) {
            case REASON -> answer.kind() == Kind.CONSTRAINT ? answer
                    : new Answer(answer.kind(), null, answer.name() + "_PLANTED", answer.index(), null, null);
            case INDEX -> answer.kind() != Kind.SYNTAX && answer.kind() != Kind.LIMIT ? answer
                    : new Answer(answer.kind(), null, answer.name(), answer.index() == null ? 0 : answer.index() + 1,
                            null, answer.bound());
            case CONSTRAINT -> answer.kind() != Kind.CONSTRAINT ? answer
                    : new Answer(Kind.CONSTRAINT, null, answer.name() + "_PLANTED", null, answer.count(),
                            answer.bound());
            case COUNT -> answer.kind() != Kind.CONSTRAINT ? answer
                    : new Answer(Kind.CONSTRAINT, null, answer.name(), null,
                            answer.count() == null ? 0L : answer.count() + 1, answer.bound());
            case BOUND -> answer.kind() != Kind.CONSTRAINT && answer.kind() != Kind.LIMIT ? answer
                    : new Answer(answer.kind(), null, answer.name(), answer.index(), answer.count(),
                            answer.bound() == null ? 0L : answer.bound() + 1);
            case KIND -> new Answer(answer.kind() == Kind.SYNTAX ? Kind.UNWRITABLE : Kind.SYNTAX, null, answer.name(),
                    answer.kind() == Kind.SYNTAX ? null : answer.index(), null, null);
            default -> answer;
        };
    }
}
