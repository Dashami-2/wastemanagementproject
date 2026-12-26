# EcoTrack Waste Management

EcoTrack is a Java/Spring Boot and MySQL database project for tracking neighborhood waste bins and collection activity. The dashboard reads its operational data from MySQL; it is not a live sensor integration.

## Requirements

- JDK 17 or later
- Maven 3.9 or later
- MySQL 8 or later

## Run locally on Windows

1. Start MySQL and create the database:

   ```powershell
   mysql -u root -p < database\create-database.sql
   ```

2. Set the credentials for your local MySQL account:

   ```powershell
   $env:DB_USERNAME = "root"
   $env:DB_PASSWORD = "your-local-mysql-password"
   ```

   `DB_URL` is optional and defaults to `jdbc:mysql://localhost:3306/ecotrack`.

3. Start the application from the project folder:

   ```powershell
   mvn spring-boot:run
   ```

4. Open <http://localhost:8080>. Create an operator account from the sign-in page.

Do not open `index.html` directly from disk. The browser's `file://` pages cannot use EcoTrack's secure API or save operational data.
If port 8080 is already in use, set `$env:PORT = "8081"` before running Maven and open <http://localhost:8081> instead.

On startup, `src/main/resources/schema.sql` creates the tables and indexes. If the tables are empty, EcoTrack adds six sample bins, four collectors, and a few historical collections. It does not create a default user or password.

## Database design

- `operators`: operator profile and BCrypt password hash; email is unique.
- `waste_bins`: bin identifier, location, category, capacity, current fill percentage, and last-emptied time.
- `collectors`: collection crew and availability.
- `collections`: pickup history, linked to a bin, collector, and the operator who recorded it; weight is optional.

Foreign keys keep collection records attached to valid bins, collectors, and operators. Indexes support sorting bins by fill level and retrieving collection history by date. The schema is in `src/main/resources/schema.sql`; database creation is in `database/create-database.sql`.

## Main database workflows

- Sign up and sign in with a database-backed operator account.
- Add bins and update fill levels from the priority queue.
- Assign an active collector, optionally record pickup weight, and log a collection. The bin is marked empty and the history row is written in one transaction.
- View pickup counts, urgent-bin counts, collection weights, category totals, and recent history from database queries.

The application uses session authentication, BCrypt password hashing, and CSRF protection. Keep database credentials in environment variables; do not commit them.

## Tests

Run `mvn test`. Integration tests use an isolated in-memory H2 database; the application itself uses MySQL.
