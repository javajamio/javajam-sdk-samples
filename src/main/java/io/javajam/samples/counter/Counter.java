package io.javajam.samples.counter;

import io.javajam.sdk.Service;
import io.javajam.sdk.context.AccumulateContext;
import io.javajam.sdk.context.RefineContext;
import io.javajam.sdk.entity.AccumulateItem;
import io.javajam.sdk.entity.Result;
import io.javajam.sdk.entity.WorkItem;
import io.javajam.sdk.util.Bytes;

import java.util.List;

public final class Counter implements Service {

    // in-core: heavy, parallel, off-chain
    @Override
    public Bytes refine(RefineContext ctx, WorkItem item) {
        return Bytes.ofLong(item.payload().length());
    }

    // on-chain: small state change
    @Override
    public void accumulate(AccumulateContext ctx, List<AccumulateItem> items) {
        long total = ctx.storage().getLong("total");
        for(AccumulateItem item : items) {
            if(item instanceof Result r && r.isOk()) total += r.output().toLong();
        }
        ctx.storage().putLong("total", total);
    }
}
