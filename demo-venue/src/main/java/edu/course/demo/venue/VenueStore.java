package edu.course.demo.venue;

import java.util.ArrayList;
import java.util.List;

/** 内存记录：一条登记保存为 "活动编号:场地名称"。 */
public final class VenueStore {
    private final List<String> records = new ArrayList<>();

    public void save(String record) {
        records.add(record);
    }

    public int count() {
        return records.size();
    }

    public List<String> getRecords() {
        return List.copyOf(records);
    }
}
