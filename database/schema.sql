-- ENUMS
CREATE TYPE vehicle_energy_type AS ENUM (
  'gasoline',
  'diesel',
  'electric',
  'hybrid_gasoline',
  'hybrid_diesel',
  'plug_in_hybrid_gasoline',
  'plug_in_hybrid_diesel',
  'glp',
  'gnc',
  'hydrogen',
  'ethanol'
);

CREATE TYPE gearbox_type AS ENUM (
  'torque_converter',
  'dual_clutch',
  'semi_automatic',
  'cvt',
  'automatic',
  'manual'
);

CREATE TYPE vehicle_type AS ENUM (
  'car',
  'bike',
  'van',
  'truck',
  'quad',
  'agricultural'
);

CREATE TYPE driving_type AS ENUM (
  'slow',
  'normal',
  'fast'
);

CREATE TYPE fuel_type AS ENUM (
  'gasoline_95',
  'gasoline_98',
  'diesel',
  'diesel_premium',
  'biodiesel',
  'electricity',
  'e85',
  'glp',
  'gnc',
  'hydrogen'
);

CREATE TYPE refueling_type AS ENUM (
  'complete',
  'partial',
  'initial'
);

CREATE TYPE tire_type AS ENUM (
  'summer',
  'winter',
  'allseason'
);

CREATE TYPE expense_type AS ENUM (
  'maintenance',
  'repair',
  'insurance',
  'fines',
  'oil',
  'toll',
  'washing',
  'taxes',
  'inspection',
  'homologation',
  'tuning',
  'tire_change',
  'financing',
  'spare_parts',
  'parking',
  'matriculation',
  'vehicle_purchase',
  'vehicle_sale'
);

CREATE TYPE tire_axle_enum AS ENUM (
  'FRONT',
  'REAR'
);

CREATE TYPE friendship_status AS ENUM (
  'PENDING',
  'ACCEPTED',
  'REJECTED'
);

-- USERS
CREATE TABLE users (
  id SERIAL PRIMARY KEY,
  username VARCHAR(15) UNIQUE NOT NULL,
  email VARCHAR(254) UNIQUE NOT NULL,
  password VARCHAR(255),
  first_name VARCHAR(100),
  last_name VARCHAR(100),
  profile_public BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- GOOGLE ACCOUNTS
CREATE TABLE google_accounts (
  user_id INT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  google_subject VARCHAR(255) UNIQUE NOT NULL
);

-- VEHICLES
CREATE TABLE vehicles (
  id SERIAL PRIMARY KEY,
  user_id INT NOT NULL,
  vehicle_type vehicle_type NOT NULL,
  brand VARCHAR NOT NULL,
  model VARCHAR NOT NULL,
  power INT NOT NULL,
  cc INT,
  year INT NOT NULL,
  odometer INT,
  plate VARCHAR(20),
  vehicle_energy_type vehicle_energy_type NOT NULL,
  tank_capacity DECIMAL(5,2) NOT NULL,
  gearbox gearbox_type NOT NULL,
  official_consumption DECIMAL(5,2),
  avg_consumption DOUBLE PRECISION DEFAULT NULL,
  fuel_entries_count INT DEFAULT 0,
  is_public BOOLEAN DEFAULT FALSE,
  show_fuel_data BOOLEAN DEFAULT TRUE,
  show_expenses BOOLEAN DEFAULT FALSE,
  show_statistics BOOLEAN DEFAULT TRUE,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- FUEL ENTRIES
CREATE TABLE fuel_entries (
  id SERIAL PRIMARY KEY,
  vehicle_id INT NOT NULL,
  date DATE NOT NULL,
  odometer INT,
  refueling refueling_type NOT NULL,
  fuel_type fuel_type NOT NULL,
  distance DECIMAL(6,2) NOT NULL,
  liters DECIMAL(6,2) NOT NULL,
  price_total DECIMAL(8,2) NOT NULL,
  price_per_liter DECIMAL(5,3) NOT NULL,
  driving_type driving_type NOT NULL,
  tire_type tire_type NOT NULL,
  highway BOOLEAN DEFAULT FALSE,
  city BOOLEAN DEFAULT FALSE,
  road BOOLEAN DEFAULT FALSE,
  ac BOOLEAN DEFAULT FALSE,
  heating BOOLEAN DEFAULT FALSE,
  trailer BOOLEAN DEFAULT FALSE,
  board_consumption DECIMAL(5,2),
  average_speed INT,
  notes TEXT,

  FOREIGN KEY (vehicle_id) REFERENCES vehicles(id) ON DELETE CASCADE
);

-- TIRE SETS
CREATE TABLE tire_sets (
  id SERIAL PRIMARY KEY,
  vehicle_id INT NOT NULL,
  brand VARCHAR(100) NOT NULL,
  model VARCHAR(100) NOT NULL,
  size VARCHAR(50) NOT NULL,
  axle tire_axle_enum NOT NULL,
  installation_date DATE NOT NULL,
  installation_odometer INT NOT NULL,
  removal_odometer INT,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
    
  FOREIGN KEY (vehicle_id) REFERENCES vehicles(id) ON DELETE CASCADE
);

-- EXPENSES
CREATE TABLE expenses (
  id SERIAL PRIMARY KEY,
  vehicle_id INT NOT NULL,
  date DATE NOT NULL,
  type expense_type NOT NULL,
  description VARCHAR(255),
  cost DECIMAL(8,2) NOT NULL,
  tire_set_id INT,
  next_maintenance_km INT,
  next_maintenance_date DATE,

  FOREIGN KEY (vehicle_id) REFERENCES vehicles(id) ON DELETE CASCADE,
  FOREIGN KEY (tire_set_id) REFERENCES tire_sets(id) ON DELETE SET NULL
);

-- REMINDERS
CREATE TABLE reminders (
  id SERIAL PRIMARY KEY,
  vehicle_id INT NOT NULL REFERENCES vehicles(id) ON DELETE CASCADE,
  title VARCHAR(120) NOT NULL,
  notes VARCHAR(500),
  target_odometer INT CHECK (target_odometer > 0),
  target_date DATE,
  completed_expense_id INT UNIQUE REFERENCES expenses(id) ON DELETE SET NULL,
  legacy_expense_id INT UNIQUE REFERENCES expenses(id) ON DELETE SET NULL,
  CONSTRAINT chk_reminder_schedule CHECK (target_odometer IS NOT NULL OR target_date IS NOT NULL)
);
CREATE INDEX idx_reminders_vehicle ON reminders(vehicle_id, id DESC);

-- BADGES
CREATE TABLE badges (
  id SERIAL PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  description TEXT NOT NULL,
  icon_name VARCHAR(50) NOT NULL
);

-- USER BADGES
CREATE TABLE user_badges (
  id SERIAL PRIMARY KEY,
  user_id INT NOT NULL,
  badge_id INT NOT NULL,
  vehicle_id INT,
  earned_date DATE NOT NULL DEFAULT CURRENT_DATE,

  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (badge_id) REFERENCES badges(id) ON DELETE CASCADE,
  FOREIGN KEY (vehicle_id) REFERENCES vehicles(id) ON DELETE SET NULL,
  CONSTRAINT uq_user_badges_user_badge UNIQUE (user_id, badge_id)
);

-- FRIENDSHIPS
CREATE TABLE friendships (
  id SERIAL PRIMARY KEY,
  requester_id INT NOT NULL,
  addressee_id INT NOT NULL,
  status friendship_status NOT NULL DEFAULT 'PENDING',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

  CONSTRAINT chk_friendships_distinct_users CHECK (requester_id <> addressee_id),
  FOREIGN KEY (requester_id) REFERENCES users(id) ON DELETE CASCADE,
  FOREIGN KEY (addressee_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_vehicles_user_id ON vehicles(user_id);
CREATE INDEX idx_fuel_entries_vehicle_date ON fuel_entries(vehicle_id, date DESC, id DESC);
CREATE INDEX idx_expenses_vehicle_date ON expenses(vehicle_id, date DESC, id DESC);
CREATE INDEX idx_tire_sets_vehicle_date ON tire_sets(vehicle_id, installation_date DESC);
CREATE INDEX idx_user_badges_user_id ON user_badges(user_id);
CREATE INDEX idx_friendships_requester_id ON friendships(requester_id);
CREATE INDEX idx_friendships_addressee_id ON friendships(addressee_id);
CREATE INDEX idx_friendships_status ON friendships(status);
CREATE UNIQUE INDEX uq_friendships_user_pair
  ON friendships(LEAST(requester_id, addressee_id), GREATEST(requester_id, addressee_id));
CREATE UNIQUE INDEX uq_tire_sets_active_axle
  ON tire_sets(vehicle_id, axle)
  WHERE is_active = TRUE;

INSERT INTO badges (name, description, icon_name) VALUES
('Cliente Habitual', 'Has registrado tus primeros 10 repostajes.', 'fuel'),
('Gestor Eficiente', 'Has registrado 10 gastos en tu vehículo.', 'receipt'),
('Pie de Pluma', 'Has consolidado un consumo medio igual o inferior a 5.0 L/100km.', 'leaf'),
('Mecánico de Confianza', 'Has registrado 5 mantenimientos o cambios de neumáticos.', 'wrench');
