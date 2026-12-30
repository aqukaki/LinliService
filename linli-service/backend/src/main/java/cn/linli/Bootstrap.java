package cn.linli;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class Bootstrap implements ApplicationRunner {
    private final Db db;
    private final PasswordEncoder passwords;

    @Value("${linli.demo}")
    boolean demo;

    @Value("${DEMO_SAMPLES:false}")
    boolean samples;

    @Value("${linli.admin-password}")
    String adminPassword;

    Bootstrap(Db db, PasswordEncoder passwords) {
        this.db = db;
        this.passwords = passwords;
    }

    @Transactional
    public void run(ApplicationArguments args) {
        if (db.count("select count(*) from sys_role") != 0) {
            if (demo && samples) DemoSamples.community(db);
            return;
        }
        if (!demo
                && (adminPassword.length() < 8
                        || adminPassword.isBlank()
                        || adminPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                                > 72))
            throw new IllegalStateException("首次启动需指定 ADMIN_PASSWORD 或使用演示模式 DEMO_DATA=true");
        db.exec(
                "insert into sys_role(id,code,name) values"
                        + " (1,'RESIDENT','居民'),(2,'STAFF','社区工作人员'),(3,'ADMIN','系统管理员')");
        db.exec(
                """
                insert into dict_entry(group_code,code,name) values
                ('NOTICE','LIFE','生活通知'),('NOTICE','SERVICE','公共服务'),
                ('REPAIR','LIGHT','照明维修'),('REPAIR','WATER','水电维修'),('REPAIR','OTHER','其他维修'),
                ('FEEDBACK','COMPLAINT','投诉'),('FEEDBACK','SUGGESTION','建议'),
                ('ITEM','BOOK','书籍'),('ITEM','HOME','居家用品'),('ITEM','OTHER','其他')
                """);
        String hash = passwords.encode(demo ? "Linli@2026" : adminPassword);
        account("admin", "林管理员", 3, null, hash);
        if (demo) {
            db.exec("insert into building(code,name) values ('A','1 栋'),('B','2 栋')");
            db.exec(
                    "insert into house(building_id,room_no) values"
                            + " (1,'101'),(1,'102'),(2,'201'),(2,'202')");
            account("staff", "陈社工", 2, null, hash);
            account("resident", "周小禾", 1, 1L, hash);
            account("neighbor", "吴青", 1, 1L, hash);
            account("friend", "李悦", 1, 4L, hash);
            if (samples) {
                DemoSamples.populate(db);
                DemoSamples.community(db);
            }
        }
    }

    void account(String username, String name, int role, Long house, String hash) {
        db.exec(
                "insert into sys_user(username,name,role_id,house_id,password_hash,status,phone)"
                        + " values (?,?,?,?,?,'ACTIVE',?)",
                username,
                name,
                role,
                house,
                hash,
                "1380000000" + role);
    }
}
