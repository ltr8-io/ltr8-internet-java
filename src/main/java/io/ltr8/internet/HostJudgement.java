package io.ltr8.internet;

import io.ltr8.internet.HostSyntaxException.Reason;

/**
 * A host refused, worded: what {@link HostName#judge} leaves where it is asked for words, and {@link Host}'s reading
 * answers given {@link #WORDS} for its refusal. Only a refusal that is worded builds one; the others answer the
 * reason and index alone.
 *
 * @param idnaViolation the IDNA2008 rule broken, or null
 */
record HostJudgement(Reason reason, int index, String detail, Idna.Violation idnaViolation) {

    /** The refusal that asks {@link Host}'s reading for its words. */
    static final Object WORDS = new Object();

    HostJudgement at(int moved) {
        return new HostJudgement(reason, moved, detail, idnaViolation);
    }
}
