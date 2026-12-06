package edu.course.demo.venue;

import edu.course.minispring.core.annotation.Monitored;
import edu.course.minispring.core.annotation.Qualifier;

/** 登记流程：保存记录 → 生成回执 → 发送通知 → 返回回执。 */
public final class VenueService implements VenueOperations {
    private final VenueStore store;
    private final NoticeSender noticeSender;

    public VenueService(VenueStore store,
                        @Qualifier("emailNotice") NoticeSender noticeSender) {
        this.store = store;
        this.noticeSender = noticeSender;
    }

    @Monitored
    @Override
    public String reserve(String activityId, String room, String leader) {
        store.save(activityId + ":" + room);
        String receipt = "场地已登记:" + activityId + ":" + room;
        noticeSender.send(leader, receipt);
        return receipt;
    }

    @Override
    public int getRegisteredCount() {
        return store.count();
    }
}
