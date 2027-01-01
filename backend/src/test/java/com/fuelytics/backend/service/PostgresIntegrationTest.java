package com.fuelytics.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import jakarta.persistence.EntityManagerFactory;
import jakarta.validation.Validation;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import com.fuelytics.backend.dto.*;
import com.fuelytics.backend.entity.*;
import com.fuelytics.backend.entity.enums.*;
import com.fuelytics.backend.notification.InAppNotification;
import com.fuelytics.backend.repository.*;
import com.fuelytics.backend.security.*;

// Opt-in only. This test cannot read DB_URL or connect to Neon/production.
// Creates its own random schema in a disposable, loopback-only fuelytics_test database.
@EnabledIfEnvironmentVariable(named="FUELYTICS_TEST_DB_URL", matches="jdbc:postgresql://(?:127[.]0[.]0[.]1|localhost):[0-9]+/fuelytics_test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresIntegrationTest {
    private String schema, url, username, password;
    private AnnotationConfigApplicationContext context;
    private TransactionTemplate tx;
    private final AtomicInteger names = new AtomicInteger();

    @BeforeAll void start() throws Exception {
        url = System.getenv("FUELYTICS_TEST_DB_URL");
        username = System.getenv("FUELYTICS_TEST_DB_USER"); password = System.getenv("FUELYTICS_TEST_DB_PASSWORD");
        schema = "fuelytics_it_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = DriverManager.getConnection(url, username, password); var sql = connection.createStatement()) {
            sql.execute("CREATE SCHEMA " + schema);
            sql.execute("SET search_path TO " + schema);
            ScriptUtils.executeSqlScript(connection, new FileSystemResource(Path.of("..", "database", "schema.sql")));
        }
        context = new AnnotationConfigApplicationContext();
        var dataSource = new DriverManagerDataSource(url + "?currentSchema=" + schema, username, password);
        context.registerBean(DataSource.class, () -> dataSource);
        context.registerBean(JdbcTemplate.class, () -> new JdbcTemplate(dataSource));
        context.registerBean(GasStationRepository.class);
        context.registerBean(FuelStationRepository.class);
        context.registerBean(FuelStationService.class);
        context.register(JpaConfiguration.class);
        context.registerBean(ConsumptionCalculator.class);
        context.registerBean(BadgeService.class, () -> mock(BadgeService.class));
        context.registerBean(BCryptPasswordEncoder.class, () -> new BCryptPasswordEncoder(4));
        context.registerBean(JwtService.class, () -> {
            var jwt = mock(JwtService.class); when(jwt.generateToken(anyString(), anyInt())).thenReturn("isolated-test-token"); return jwt;
        });
        context.registerBean(ApplicationEventPublisher.class, () -> mock(ApplicationEventPublisher.class));
        context.registerBean(jakarta.validation.Validator.class, () -> Validation.buildDefaultValidatorFactory().getValidator());
        context.registerBean(UserService.class); context.registerBean(VehicleService.class);
        context.registerBean(FuelingService.class); context.registerBean(ExpenseService.class);
        context.registerBean(MaintenanceReminderService.class); context.registerBean(HistoryService.class);
        context.registerBean(GoogleAccountService.class); context.registerBean(ExportService.class);
        context.registerBean(UserNotificationService.class);
        context.refresh();
        tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    }
    @AfterAll void stop() throws Exception {
        if (context != null) context.close();
        if (schema != null) try (var connection = DriverManager.getConnection(url, username, password); var sql = connection.createStatement()) {
            // The schema name is generated above; no application schema is ever dropped.
            sql.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }
    @Configuration @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses=UserRepository.class)
    static class JpaConfiguration {
        @Bean LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
            var factory = new LocalContainerEntityManagerFactoryBean(); factory.setDataSource(dataSource);
            factory.setPackagesToScan("com.fuelytics.backend.entity"); factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "none",
                    "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl"));
            return factory;
        }
        @Bean PlatformTransactionManager transactionManager(EntityManagerFactory factory) { return new JpaTransactionManager(factory); }
    }
    private <T> T bean(Class<T> type) { return context.getBean(type); }

    @Test void nationalCatalogIsIncrementalAndSurvivesInvalidOrInterruptedImports() {
        var migration = new ResourceDatabasePopulator(
                new ClassPathResource("db/migrations/2026-12-30-gas-stations.sql"));
        migration.execute(bean(DataSource.class));
        migration.execute(bean(DataSource.class));
        var repository = bean(GasStationRepository.class);
        var db = bean(JdbcTemplate.class);
        var stations = new ArrayList<GasStation>();
        for (int i = 1; i <= 10; i++) {
            stations.add(station(i, "1,499"));
        }
        var initial = repository.synchronize(repository.loadActive(), stations);
        var restored = repository.loadActive();
        assertEquals(new HashSet<>(stations), new HashSet<>(restored.stations()));
        assertEquals(initial.modifiedAt(), restored.modifiedAt());
        assertEquals(initial.modifiedAt(), repository.synchronize(restored, stations).modifiedAt());
        var ids = db.queryForList("SELECT id FROM gas_stations ORDER BY external_id", Long.class);

        var changes = new ArrayList<>(stations);
        changes.remove(9);
        changes.set(0, station(1, "1,601"));
        var updated = repository.synchronize(restored, changes);
        assertEquals(9, repository.loadActive().stations().size());
        assertEquals(1, db.queryForObject("SELECT count(*) FROM gas_stations WHERE NOT active", Integer.class));
        assertEquals(1.601, db.queryForObject(
                "SELECT (prices->>'Gasoleo A')::float8 FROM gas_stations WHERE external_id = '1'", Double.class));
        assertEquals(8, db.queryForObject("SELECT count(*) FROM gas_stations WHERE updated_at = ?",
                Integer.class, java.sql.Timestamp.from(initial.modifiedAt())));
        assertThrows(IllegalArgumentException.class, () -> repository.synchronize(updated, List.of(stations.get(0))));
        assertEquals(updated.modifiedAt(), repository.loadActive().modifiedAt());

        // A second instance can still be holding the previous version of the catalog.
        var recovered = repository.synchronize(restored, stations);
        assertEquals(ids, db.queryForList("SELECT id FROM gas_stations ORDER BY external_id", Long.class));
        assertEquals(new HashSet<>(stations), new HashSet<>(repository.loadActive().stations()));

        var broken = new ArrayList<>(stations);
        for (int i = 11; i <= 510; i++) {
            broken.add(station(i, "1,500"));
        }
        broken.add(GasStationService.parseStations("""
                {"ListaEESSPrecio":[{"IDEESS":"511","Latitud":"100"}]}
                """).get(0));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> repository.synchronize(recovered, broken));
        assertEquals(10, db.queryForObject("SELECT count(*) FROM gas_stations", Integer.class));
        assertEquals(recovered.modifiedAt(), repository.loadActive().modifiedAt());
    }

    private GasStation station(int id, String price) {
        return GasStationService.parseStations("""
                {"ListaEESSPrecio":[{"IDEESS":"%d","Rótulo":"Estación","Municipio":"León",
                 "Latitud":"42,6","Longitud (WGS84)":"-5,57","Precio Gasoleo A":"%s"}]}
                """.formatted(id, price)).get(0);
    }

    @Test void inboxPagesPreserveGlobalUnreadCount() {
        var user = owner();
        var service = bean(UserNotificationService.class);
        tx.executeWithoutResult(status -> {
            for (int i = 1; i <= 21; i++) service.record(new InAppNotification(
                    user.getId(), InAppNotification.Type.BADGE_EARNED, i, "Aviso " + i));
        });
        var first = service.getInbox(user.getEmail(), 1);
        var second = service.getInbox(user.getEmail(), 2);
        assertTrue(first.hasNext());
        assertEquals(20, first.items().size());
        assertFalse(second.hasNext());
        assertEquals(1, second.items().size());
        assertEquals(21, second.unreadCount());
        assertFalse(first.items().contains(second.items().get(0)));
        service.markRead(user.getEmail(), second.items().get(0).id());
        assertEquals(20, service.getInbox(user.getEmail(), 1).unreadCount());
    }

    @Test void badgeNoticeIsUniqueWhileInInbox() {
        User user = owner();
        var service = bean(UserNotificationService.class);
        var event = new InAppNotification(user.getId(), InAppNotification.Type.BADGE_EARNED, 1, "En marcha");
        service.record(event);
        service.record(event);
        assertEquals(1, service.getInbox(user.getEmail()).unreadCount());
        bean(JdbcTemplate.class).update("UPDATE notifications SET created_at = now() - interval '181 days' WHERE user_id = ?", user.getId());
        service.deleteExpired();
        assertTrue(service.getInbox(user.getEmail()).items().isEmpty());
        service.record(event);
        assertEquals(1, service.getInbox(user.getEmail()).unreadCount());
    }

    @Test void notificationReadsArePrivateAndRetentionDependsOnReadState() {
        User recipient = owner();
        User other = owner();
        var service = bean(UserNotificationService.class);
        var repository = bean(UserNotificationRepository.class);
        var event = new InAppNotification(recipient.getId(), InAppNotification.Type.FRIEND_ACCEPTED, 1, "Amigo");
        Instant now = Instant.now();
        var oldRead = repository.save(new UserNotification(event, now.minus(100, ChronoUnit.DAYS)));
        var oldUnread = repository.save(new UserNotification(event, now.minus(100, ChronoUnit.DAYS)));
        repository.save(new UserNotification(event, now.minus(181, ChronoUnit.DAYS)));
        service.record(event);

        service.markRead(other.getEmail(), oldRead.getId());
        service.markAllRead(other.getEmail());
        assertEquals(4, service.getInbox(recipient.getEmail()).unreadCount());
        assertTrue(service.getInbox(other.getEmail()).items().isEmpty());

        service.markRead(recipient.getEmail(), oldRead.getId());
        service.deleteExpired();
        var inbox = service.getInbox(recipient.getEmail());
        assertEquals(2, inbox.unreadCount());
        assertEquals(2, inbox.items().size());
        assertEquals(oldUnread.getId(), inbox.items().get(1).id());
        service.markAllRead(recipient.getEmail());
        assertEquals(0, service.getInbox(recipient.getEmail()).unreadCount());
    }
    @Test void maintenanceNotificationIsPrivateAndKeepsItsReadStateUntilTheReminderIsCompleted() {
        User recipient = owner();
        User visitor = owner();
        Vehicle vehicle = vehicle(recipient);
        var reminders = bean(MaintenanceReminderService.class);
        var service = bean(UserNotificationService.class);
        var reminder = reminders.save(vehicle.getId(), null,
                new MaintenanceReminderDTO("Revisión", null, 1500, null), recipient.getEmail());

        assertTrue(service.getInbox(visitor.getEmail()).items().isEmpty());
        var first = service.getInbox(recipient.getEmail());
        assertEquals(1, first.unreadCount());
        var notice = first.items().get(0);
        assertEquals(InAppNotification.Type.MAINTENANCE_DUE, notice.type());
        assertEquals(reminder.id(), notice.referenceId());
        assertEquals(vehicle.getId(), notice.vehicleId());
        assertFalse(notice.overdue());

        service.markRead(recipient.getEmail(), notice.id());
        var read = service.getInbox(recipient.getEmail());
        assertEquals(0, read.unreadCount());
        assertEquals(List.of(notice.id()), read.items().stream().map(UserNotificationService.Notice::id).toList());

        var maintenance = tx.execute(status -> {
            var expense = new Expense();
            expense.setVehicle(vehicle);
            expense.setDate(LocalDate.now());
            expense.setType(ExpenseType.maintenance);
            expense.setCost(BigDecimal.TEN);
            return bean(ExpenseRepository.class).save(expense);
        });
        reminders.complete(vehicle.getId(), reminder.id(), maintenance.getId(), recipient.getEmail());
        assertTrue(service.getInbox(recipient.getEmail()).items().isEmpty());
    }

    @Test void duplicateEmailKeepsOriginalCredentialsAndLeavesOtherUsernameFree() {
        User original = owner();
        assertEquals(Boolean.FALSE, original.getProfilePublic());
        var dto = new UserRegisterDTO();
        dto.setEmail(" " + original.getEmail().toUpperCase(Locale.ROOT) + " ");
        dto.setUsername("other" + names.incrementAndGet());
        dto.setPassword("DifferentPass2");
        var service = bean(UserService.class);
        assertTrue(service.emailExists(" " + original.getEmail().toUpperCase(Locale.ROOT) + " "));
        var conflict = assertThrows(ResponseStatusException.class, () -> service.register(dto));
        assertEquals(409, conflict.getStatusCode().value());
        assertEquals("El correo electrónico ya está registrado", conflict.getReason());
        var users = bean(UserRepository.class);
        assertFalse(users.existsByUsername(dto.getUsername()));
        var unchanged = users.findByEmail(original.getEmail());
        assertEquals(original.getId(), unchanged.getId());
        assertEquals(original.getPassword(), unchanged.getPassword());
        assertEquals(original.getUsername(), unchanged.getUsername());
    }

    private User owner() {
        var dto = new UserRegisterDTO(); String name = "review" + names.incrementAndGet();
        dto.setUsername(name); dto.setEmail(name + "@example.com"); dto.setPassword("ExamplePass1");
        bean(UserService.class).register(dto);
        return bean(UserRepository.class).findByEmail(dto.getEmail());
    }
    private Vehicle vehicle(User user) {
        return tx.execute(status -> {
            var vehicle = new Vehicle(); vehicle.setUser(user); vehicle.setBrand("Prueba"); vehicle.setModel("Aislado");
            vehicle.setVehicleType(VehicleType.car); vehicle.setVehicleEnergyType(VehicleEnergyType.diesel);
            vehicle.setGearbox(GearboxType.manual); vehicle.setTankCapacity(new BigDecimal("50")); vehicle.setYear(2020); vehicle.setOdometer(1000);
            return bean(VehicleRepository.class).saveAndFlush(vehicle);
        });
    }
    private FuelEntry entry(Vehicle vehicle, int id, RefuelingType type, String distance, String quantity) {
        var entry = ReleaseCorrectionsTest.entry(id,"2026-01-01",type,distance,quantity,"40");
        entry.setId(null); entry.setPricePerLiter(new BigDecimal("1.5")); entry.setDrivingType(DrivingType.normal); entry.setTireType(TireType.summer); entry.setVehicle(vehicle); entry.setOdometer(1000 + id * 100); return entry;
    }
    @Test void batchPrivacyRollsBackWhenAnyVehicleIsUnavailable() {
        User user = owner();
        Vehicle first = vehicle(user), other = vehicle(owner());
        assertFalse(user.getProfilePublic());
        var privacy = new UserPrivacyDTO();
        privacy.setProfilePublic(true);
        var prefs = new UserPrivacyDTO.VehiclePrivacy(first.getId(), true, true, false, true, false);
        privacy.setVehicles(java.util.List.of(prefs, new UserPrivacyDTO.VehiclePrivacy(other.getId(), true, true, true, true, false)));
        assertThrows(ResponseStatusException.class, () -> bean(UserService.class).updatePrivacy(user.getEmail(), privacy));
        assertFalse(Boolean.TRUE.equals(bean(VehicleRepository.class).findById(first.getId()).orElseThrow().getIsPublic()));
        assertFalse(bean(UserRepository.class).findByEmail(user.getEmail()).getProfilePublic());
        privacy.setVehicles(java.util.List.of(prefs));
        bean(UserService.class).updatePrivacy(user.getEmail(), privacy);
        assertEquals(1, bean(UserService.class).getPublicProfile(user.getUsername(), null).vehicles().size());
        var vehicles = bean(VehicleRepository.class);
        tx.executeWithoutResult(status -> vehicles.findById(first.getId()).orElseThrow().setAvgConsumption(5.25));
        var page = org.springframework.data.domain.PageRequest.of(0, 1);
        assertEquals(1, vehicles.getGlobalRanking(page).size());
        assertEquals(first.getId(), vehicles.getFriendsRanking(user.getId(), page).get(0).getVehicleId());
    }

    @Test void zeroDistanceBoundaryAndTripMatchOnEveryPage() {
        User user = owner();
        Vehicle car = vehicle(user);
        var base = entry(car, 1, RefuelingType.initial, "0", "40");
        var reset = entry(car, 2, RefuelingType.complete, "0", "10");
        var last = entry(car, 3, RefuelingType.complete, "100", "10");
        last.setDrivingMinutes(90);
        bean(FuelingRepository.class).saveAllAndFlush(java.util.List.of(base, reset, last));
        var history = bean(HistoryService.class);
        var row = history.statistics(car.getId(), user.getEmail()).get(2);
        assertEquals(90L, row.verifiedMinutes());
        assertEquals(0, new BigDecimal("10").compareTo(row.displayConsumption()));
        assertEquals(row.displayConsumption(), history.fuelings(car.getId(),user.getEmail(),1,1).content().get(0).displayConsumption());
        assertTrue(history.expenseSeries(car.getId(), user.getEmail()).isEmpty());
        assertEquals(0, bean(ExpenseRepository.class).badgeCounts(car.getId(), java.util.Set.of(ExpenseType.maintenance)).getTotal());
    }

    @Test void registrationLoginGoogleAndPrivateProfilesPersistCorrectly() {
        User user = owner();
        var login = new UserLoginDTO(); login.setEmail(user.getEmail()); login.setPassword("ExamplePass1");
        assertEquals("isolated-test-token", bean(UserService.class).login(login).get("token"));
        assertNotEquals("ExamplePass1", user.getPassword());
        var privacy = new UserPrivacyDTO(); privacy.setProfilePublic(false); bean(UserService.class).updatePrivacy(user.getEmail(), privacy);
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> bean(UserService.class).getPublicProfile(user.getUsername(), "visitor@example.com")).getStatusCode().value());
        var google = new GoogleIdentity("subject-" + user.getId(), "google" + user.getId() + "@example.com", "Nombre", "Apellido");
        var session = bean(GoogleAccountService.class).register(google, "google" + user.getId());
        assertEquals("isolated-test-token", session.get("token"));
        assertTrue(bean(GoogleAccountService.class).login(google).isPresent());
        assertNull(bean(UserRepository.class).findByEmail(google.email()).getPassword());
    }
    @Test void historyPagesKeepFullSummariesAndConsumptionAcrossPageBoundaries() {
        User user = owner(); Vehicle vehicle = vehicle(user);
        tx.executeWithoutResult(status -> {
            var repository = bean(FuelingRepository.class);
            repository.save(entry(vehicle,1,RefuelingType.initial,"0","40"));
            repository.save(entry(vehicle,2,RefuelingType.partial,"200","20"));
            repository.save(entry(vehicle,3,RefuelingType.complete,"300","25"));
            for (int i=4;i<=35;i++) repository.save(entry(vehicle,i,RefuelingType.complete,"500","30"));
            for (int i=0;i<31;i++) { var expense=new Expense(); expense.setVehicle(vehicle); expense.setDate(LocalDate.of(2026,1,1)); expense.setType(ExpenseType.insurance); expense.setCost(new BigDecimal("10")); bean(ExpenseRepository.class).save(expense); }
        });
        var history = bean(HistoryService.class);
        var first=history.fuelings(vehicle.getId(),user.getEmail(),1,15);
        var second=history.fuelings(vehicle.getId(),user.getEmail(),2,15);
        assertEquals(4500, bean(VehicleService.class).getVehicles(user.getEmail()).stream().filter(item -> item.getId().equals(vehicle.getId())).findFirst().orElseThrow().getOdometer());
        assertEquals(35,first.totalElements()); assertEquals(15,first.content().size()); assertEquals(3,first.totalPages());
        var ids=new HashSet<Integer>(); first.content().forEach(row -> ids.add(row.fueling().getId()));
        second.content().forEach(row -> assertTrue(ids.add(row.fueling().getId())));
        var last=history.fuelings(vehicle.getId(),user.getEmail(),999,15);
        assertEquals(3,last.page()); assertEquals(5,last.content().size());
        var complete=last.content().stream().filter(row -> row.fueling().getRefueling()==RefuelingType.complete).reduce((a,b) -> b).orElseThrow();
        assertEquals(0,new BigDecimal("9").compareTo(complete.displayConsumption()));
        var expenses=history.expenses(vehicle.getId(),user.getEmail(),2,15,2026);
        assertEquals(31,expenses.totalElements()); assertEquals(0,new BigDecimal("310").compareTo(expenses.summary().get("totalCost")));
        assertEquals(0,new BigDecimal("310").compareTo(expenses.summary().get("yearlyCost")));
        assertEquals(400,assertThrows(ResponseStatusException.class,()->history.fuelings(vehicle.getId(),user.getEmail(),0,15)).getStatusCode().value());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->history.expenses(vehicle.getId(),user.getEmail(),1,101,2026)).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->history.fuelings(vehicle.getId(),"visitor@example.com",1,15)).getStatusCode().value());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->history.expenses(vehicle.getId(),"visitor@example.com",1,15,2026)).getStatusCode().value());
    }
    @Test void vehicleTransactionsStayInHistoryWithoutChangingOperatingTotals() {
        User user = owner();
        Vehicle vehicle = vehicle(user);
        var service = bean(ExpenseService.class);
        var amounts = Map.of(ExpenseType.vehicle_purchase, "8000", ExpenseType.insurance, "85",
                ExpenseType.vehicle_sale, "6500");
        var dates = Map.of(ExpenseType.vehicle_purchase, LocalDate.of(2025, 12, 1),
                ExpenseType.insurance, LocalDate.of(2026, 1, 1), ExpenseType.vehicle_sale, LocalDate.of(2026, 3, 1));
        for (var entry : amounts.entrySet()) {
            var expense = new ExpenseDTO();
            expense.setVehicleId(vehicle.getId());
            expense.setType(entry.getKey());
            expense.setDate(dates.get(entry.getKey()));
            expense.setCost(new BigDecimal(entry.getValue()));
            service.createExpense(expense, user.getEmail());
        }

        var history = bean(HistoryService.class).expenses(vehicle.getId(), user.getEmail(), 1, 15, 2026);
        assertEquals(3, history.totalElements());
        assertEquals(dates.get(ExpenseType.vehicle_purchase), history.startDate());
        assertEquals(dates.get(ExpenseType.vehicle_sale), history.endDate());
        assertEquals(0, new BigDecimal("85").compareTo(history.summary().get("totalCost")));
        assertEquals(0, new BigDecimal("85").compareTo(history.summary().get("yearlyCost")));
        assertEquals(BigDecimal.ONE, history.summary().get("monthSpan"));
        assertEquals(0, new BigDecimal("1585").compareTo(history.summary().get("netOwnershipCost")));
    }

    @Test void stationsArePrivateSearchableSnapshotsAndOnlyTheBrandCanBeShared() {
        var migration = new ResourceDatabasePopulator(
                new ClassPathResource("db/migrations/2026-12-30-fueling-stations.sql"));
        migration.execute(bean(DataSource.class));
        migration.execute(bean(DataSource.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly(); // Keep these station fixtures separate from the national import test.
            var db = bean(JdbcTemplate.class);
            var stationId = db.queryForObject("""
                    INSERT INTO gas_stations (external_id, name, address, postal_code, locality, municipality,
                        municipality_id, province, province_id, region_id, latitude, longitude, schedule, margin, sale_type, prices)
                    VALUES ('fixture', 'REPSOL', 'Calle Río, 7', '29001', '', 'Málaga', '1', 'Málaga', '29',
                        '01', 36.72, -4.42, '', '', 'P', '{}') RETURNING id
                    """, Long.class);
            var stations = bean(FuelStationService.class);
            var result = stations.search(new FuelStationService.Search("malaga rio repsol", null, null));
            assertEquals(stationId, result.get(0).station().id());
            assertEquals(stationId, stations.search(new FuelStationService.Search(null, 36.721, -4.42))
                    .get(0).station().id());
            assertTrue(stations.search(new FuelStationService.Search(null, 0.0, 0.0)).isEmpty());
            assertThrows(ResponseStatusException.class, () -> stations.search(
                    new FuelStationService.Search(null, 95.0, 0.0)));
            var user = owner();
            var other = owner();
            var car = vehicle(user);
            var service = bean(FuelingService.class);
            var dto = fuelingInput(car);
            dto.setStation(new FuelingDTO.StationInput(stationId, "Inventada", "Shell"));
            var saved = service.createFueling(dto, user.getEmail());
            assertEquals("REPSOL", saved.getStation().name());
            assertEquals("Repsol", saved.getStation().brand());
            assertEquals("Málaga", saved.getStation().municipality());
            var history = bean(HistoryService.class).fuelings(car.getId(), user.getEmail(), 1, 10);
            assertEquals(saved.getStation(), history.content().get(0).fueling().getStation());
            assertEquals(List.of(saved.getStation()), stations.options(user.getEmail(), false).recent());
            assertTrue(stations.options(other.getEmail(), false).recent().isEmpty());
            assertTrue(stations.options(user.getEmail(), true).recent().isEmpty());

            var privacy = new UserPrivacyDTO();
            privacy.setVehicles(List.of(new UserPrivacyDTO.VehiclePrivacy(car.getId(), true, true, false, false, null)));
            bean(UserService.class).updatePrivacy(user.getEmail(), privacy);
            var vehicles = bean(VehicleService.class);
            var json = tools.jackson.databind.json.JsonMapper.builder().build();
            assertFalse(json.valueToTree(vehicles.getVehicleFuelings(car.getId(), null).get(0)).has("stationBrand"));
            privacy.setVehicles(List.of(new UserPrivacyDTO.VehiclePrivacy(car.getId(), true, true, false, false, true)));
            bean(UserService.class).updatePrivacy(user.getEmail(), privacy);
            var view = json.valueToTree(vehicles.getVehicleFuelings(car.getId(), null).get(0));
            assertEquals("Repsol", view.path("stationBrand").asString());
            assertFalse(view.has("station"));
            assertFalse(view.toString().contains("Río"));
            assertFalse(view.toString().contains("Málaga"));

            db.update("UPDATE gas_stations SET active=false, name='SHELL' WHERE id=?", stationId);
            assertTrue(stations.options(user.getEmail(), false).recent().isEmpty());
            assertEquals(saved.getStation(), service.updateFueling(saved.getId(), dto, user.getEmail()).getStation());
            assertEquals(saved.getStation(), service.updateFueling(saved.getId(), fuelingInput(car), user.getEmail()).getStation());
            dto.setStation(new FuelingDTO.StationInput(null, "Mi estación privada", "BP"));
            assertNull(service.updateFueling(saved.getId(), dto, user.getEmail()).getStation().id());
            assertEquals("BP", vehicles.getVehicleFuelings(car.getId(), null).get(0).getStationBrand());
            assertEquals("Mi estación privada", stations.options(user.getEmail(), false).recent().get(0).name());
            dto.setStation(null);
            assertNull(service.updateFueling(saved.getId(), dto, user.getEmail()).getStation());
            assertTrue(stations.options(user.getEmail(), false).recent().isEmpty());
            assertNull(vehicles.getVehicleFuelings(car.getId(), null).get(0).getStationBrand());
            dto.setStation(new FuelingDTO.StationInput(stationId, null, null));
            assertThrows(ResponseStatusException.class, () -> service.createFueling(dto, user.getEmail()));
        });
    }

    private FuelingDTO fuelingInput(Vehicle vehicle) {
        var dto = new FuelingDTO();
        dto.setVehicleId(vehicle.getId());
        dto.setDate(LocalDate.of(2026, 1, 1));
        dto.setRefueling(RefuelingType.initial);
        dto.setFuelType(FuelType.diesel);
        dto.setDistance(BigDecimal.ZERO);
        dto.setLiters(new BigDecimal("30"));
        dto.setPriceTotal(new BigDecimal("45"));
        dto.setDrivingType(DrivingType.normal);
        dto.setTireType(TireType.summer);
        return dto;
    }

    @Test void confirmedFuelingCreateEditDeleteUpdatesTheVehicleOdometerSnapshot() {
        User user=owner();Vehicle vehicle=vehicle(user);var service=bean(FuelingService.class);
        var dto = fuelingInput(vehicle);
        dto.setOdometer(2000);
        var entry=service.createFueling(dto,user.getEmail());
        assertEquals(2000,bean(VehicleService.class).getVehicleById(vehicle.getId(),user.getEmail()).getOdometer());
        dto.setOdometer(2500);service.updateFueling(entry.getId(),dto,user.getEmail());
        assertEquals(2500,bean(VehicleService.class).getVehicleById(vehicle.getId(),user.getEmail()).getOdometer());
        service.deleteFueling(entry.getId(),user.getEmail());
        assertEquals(1000,bean(VehicleService.class).getVehicleById(vehicle.getId(),user.getEmail()).getOdometer());
    }
    @Test void emptyHistoryKeepsValidPaginationAndZeroSummary() {
        User user=owner(); Vehicle vehicle=vehicle(user);var history=bean(HistoryService.class);
        var fuelings=history.fuelings(vehicle.getId(),user.getEmail(),1,15);
        assertEquals(1,fuelings.page());assertEquals(1,fuelings.totalPages());assertTrue(fuelings.content().isEmpty());assertNull(fuelings.startDate());
        var expenses=history.expenses(vehicle.getId(),user.getEmail(),1,15,2026);
        assertEquals(0,expenses.totalElements());assertEquals(BigDecimal.ZERO,expenses.summary().get("totalCost"));
        assertEquals(BigDecimal.ZERO,expenses.summary().get("yearlyCost"));assertNull(expenses.endDate());
        assertEquals(400,assertThrows(ResponseStatusException.class,()->history.fuelings(vehicle.getId(),user.getEmail(),Integer.MAX_VALUE,100)).getStatusCode().value());
    }
    @Test void maintenanceLinkUnlinkAndExpenseDeletionPreserveIndependentReminder() {
        User user=owner(); Vehicle vehicle=vehicle(user); var reminders=bean(MaintenanceReminderService.class);
        var reminder=reminders.save(vehicle.getId(),null,new MaintenanceReminderDTO("Aceite",null,1200,null),user.getEmail());
        var expense=new ExpenseDTO(); expense.setVehicleId(vehicle.getId()); expense.setDate(LocalDate.of(2026,1,2));
        expense.setType(ExpenseType.maintenance); expense.setDescription("Cambio de aceite"); expense.setCost(new BigDecimal("80")); expense.setMaintenanceReminderId(reminder.id());
        var saved=bean(ExpenseService.class).createExpense(expense,user.getEmail());
        assertEquals("COMPLETED",reminders.list(vehicle.getId(),user.getEmail()).get(0).status());
        assertEquals(saved.getId(),reminders.list(vehicle.getId(),user.getEmail()).get(0).expenseId());
        var page=bean(HistoryService.class).expenses(vehicle.getId(),user.getEmail(),1,15,2026);
        assertEquals(reminder.id(),page.content().get(0).getMaintenanceReminderId());
        assertEquals("PENDING",reminders.complete(vehicle.getId(),reminder.id(),null,user.getEmail()).status());
        reminders.complete(vehicle.getId(),reminder.id(),saved.getId(),user.getEmail());
        bean(ExpenseService.class).deleteExpense(saved.getId(),user.getEmail());
        assertEquals("PENDING",reminders.list(vehicle.getId(),user.getEmail()).get(0).status());
        assertEquals(403,assertThrows(ResponseStatusException.class,()->reminders.list(vehicle.getId(),"visitor@example.com")).getStatusCode().value());
    }
    @Test void simultaneousProfileAndPrivacyUpdatesDoNotOverwriteEachOther() throws Exception {
        User user=owner(); var locked=new CountDownLatch(1); var release=new CountDownLatch(1);
        var executor=Executors.newFixedThreadPool(2);
        try {
            var profile=executor.submit(()->tx.executeWithoutResult(status->{
                var row=bean(UserRepository.class).findByEmailForUpdate(user.getEmail()); row.setFirstName("Nuevo");
                locked.countDown(); await(release); bean(UserRepository.class).saveAndFlush(row);
            }));
            assertTrue(locked.await(5,TimeUnit.SECONDS));
            var privacy=executor.submit(()->{var dto=new UserPrivacyDTO();dto.setProfilePublic(false);return bean(UserService.class).updatePrivacy(user.getEmail(),dto);});
            assertThrows(TimeoutException.class,()->privacy.get(150,TimeUnit.MILLISECONDS));
            release.countDown(); profile.get(10,TimeUnit.SECONDS); privacy.get(10,TimeUnit.SECONDS);
            User saved=bean(UserRepository.class).findByEmail(user.getEmail()); assertEquals("Nuevo",saved.getFirstName()); assertFalse(saved.getProfilePublic());
        } finally {release.countDown(); executor.shutdownNow();}
    }
    @Test void concurrentFirstFuelingAndVehicleEditCannotChangeEnergyUnderHistory() throws Exception {
        User user=owner();Vehicle vehicle=vehicle(user);var locked=new CountDownLatch(1);var release=new CountDownLatch(1);
        var executor=Executors.newFixedThreadPool(2);
        try {
            var fueling=executor.submit(()->tx.executeWithoutResult(status->{
                bean(UserRepository.class).findByEmailForUpdate(user.getEmail());bean(VehicleRepository.class).findByIdForUpdate(vehicle.getId());
                bean(FuelingRepository.class).saveAndFlush(entry(vehicle,1,RefuelingType.initial,"0","40"));locked.countDown();await(release);
            }));
            assertTrue(locked.await(5,TimeUnit.SECONDS));
            var edit=executor.submit(()->{var dto=new VehicleUpdateDTO();dto.setVehicleEnergyType(VehicleEnergyType.electric);
                return assertThrows(ResponseStatusException.class,()->bean(VehicleService.class).updateVehicle(vehicle.getId(),dto,user.getEmail()));});
            assertThrows(TimeoutException.class,()->edit.get(150,TimeUnit.MILLISECONDS));release.countDown();fueling.get(10,TimeUnit.SECONDS);
            assertEquals(409,edit.get(10,TimeUnit.SECONDS).getStatusCode().value());
            assertEquals(VehicleEnergyType.diesel,bean(VehicleRepository.class).findById(vehicle.getId()).orElseThrow().getVehicleEnergyType());
        } finally {release.countDown();executor.shutdownNow();}
    }
    private static void await(CountDownLatch latch) {try {if(!latch.await(8,TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting for isolated test");}catch(InterruptedException failure){Thread.currentThread().interrupt();throw new IllegalStateException(failure);}}
}
