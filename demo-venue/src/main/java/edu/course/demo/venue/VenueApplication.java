package edu.course.demo.venue;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.context.MiniApplicationContext;

import java.util.List;

/** 通过真实容器装配并执行场地登记的可运行入口。 */
public final class VenueApplication {
    private VenueApplication() {
    }

    public static void main(String[] args) {
        VenueDemoResult result = run();
        System.out.println("回执: " + result.receipt());
        System.out.println("登记总数: " + result.registeredCount());
        result.notices().forEach(notice ->
                System.out.println("通知 -> " + notice.recipient() + " : " + notice.message()));
    }

    public static VenueDemoResult run() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("venueStore", VenueStore.class, ScopeType.SINGLETON);
            ctx.register("emailNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
            ctx.register("campusNotice", CampusNoticeSender.class, ScopeType.SINGLETON);
            ctx.register("venueService", VenueService.class, ScopeType.SINGLETON);
            ctx.start();

            VenueOperations service = ctx.getBean(VenueOperations.class);
            String receipt = service.reserve("A-801", "教学楼 201", "小林");
            EmailNoticeSender sender = (EmailNoticeSender) ctx.getBean("emailNotice");
            return new VenueDemoResult(receipt, service.getRegisteredCount(), sender.getSentNotices());
        }
    }

    public record VenueDemoResult(String receipt, int registeredCount,
                                  List<EmailNoticeSender.SentNotice> notices) {
    }
}
