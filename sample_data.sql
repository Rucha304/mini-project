-- ============================================================================
-- BuildSync ERP - Idempotent Realistic Sample Data Seed Script
-- Database : buildsync_db (MySQL 9.7 / MariaDB InnoDB, utf8mb4)
-- Safety   :
--   * Does NOT drop, truncate, or alter any tables or schema.
--   * Does NOT delete or overwrite existing users, clients, projects, or data.
--   * Safe to execute repeatedly: every INSERT uses NOT EXISTS guards.
--   * Wrapped in a single transaction for atomic execution.
--   * All invoice paid_amount values match SUM(payments.amount) exactly.
--   * All estimate material_cost and total_cost values match their BOQ items.
-- ============================================================================

USE `buildsync_db`;

START TRANSACTION;

-- Resolve an existing active Admin (or fallback active user) without modifying users
SET @admin_id := (
    SELECT user_id
    FROM users
    WHERE status = 'Active'
    ORDER BY (role = 'Admin') DESC, user_id ASC
    LIMIT 1
);

-- ============================================================================
-- 1. CLIENTS (5 Realistic Construction Clients)
-- ============================================================================

INSERT INTO clients (client_name, email, phone, address)
SELECT 'Konkan Horizon Infra Pvt. Ltd.', 'projects@konkanhorizon.in', '+91 9822104512',
       'Plot 14, EDC Patto Plaza, Panaji, Goa 403001'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'projects@konkanhorizon.in');

INSERT INTO clients (client_name, email, phone, address)
SELECT 'Sahyadri Logistics Parks Ltd.', 'procurement@sahyadrilogistics.in', '+91 9823456108',
       'Gate 4, Chakan Industrial Area Phase II, Pune, Maharashtra 410501'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'procurement@sahyadrilogistics.in');

INSERT INTO clients (client_name, email, phone, address)
SELECT 'Mandovi Healthcare Foundation', 'facilities@mandovihealth.org', '+91 9850123940',
       'NH-66, Bambolim Medical Corridor, North Goa 403202'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'facilities@mandovihealth.org');

INSERT INTO clients (client_name, email, phone, address)
SELECT 'Deccan Precision Engineering Works', 'civil@deccanprecision.co.in', '+91 9845098721',
       'Sector 9, Verna Industrial Estate, South Goa 403722'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'civil@deccanprecision.co.in');

INSERT INTO clients (client_name, email, phone, address)
SELECT 'Westcoast Hospitality Ventures LLP', 'development@westcoasthospitality.in', '+91 9820411890',
       'Candolim Coastal Road, Bardez, Goa 403515'
WHERE NOT EXISTS (SELECT 1 FROM clients WHERE email = 'development@westcoasthospitality.in');

-- Lookup client IDs
SET @c_konkan   := (SELECT client_id FROM clients WHERE email = 'projects@konkanhorizon.in' LIMIT 1);
SET @c_sahyadri := (SELECT client_id FROM clients WHERE email = 'procurement@sahyadrilogistics.in' LIMIT 1);
SET @c_mandovi  := (SELECT client_id FROM clients WHERE email = 'facilities@mandovihealth.org' LIMIT 1);
SET @c_deccan   := (SELECT client_id FROM clients WHERE email = 'civil@deccanprecision.co.in' LIMIT 1);
SET @c_west     := (SELECT client_id FROM clients WHERE email = 'development@westcoasthospitality.in' LIMIT 1);

-- ============================================================================
-- 2. PROJECTS (8 Realistic Projects Covering All 6 ENUM Statuses)
--    Statuses: Created, Planning, In Progress, On Hold, Completed, Cancelled
-- ============================================================================

INSERT INTO projects (project_name, description, client_id, manager_id, start_date, expected_end_date, actual_end_date, budget, status)
SELECT 'Patto Commercial Tower Phase 1',
       'G+6 RCC commercial office tower with basement parking, structural glazing, and HT/LT MEP works.',
       @c_konkan, @admin_id, '2026-07-01', '2027-03-31', NULL, 28500000.00, 'In Progress'
WHERE NOT EXISTS (SELECT 1 FROM projects WHERE project_name = 'Patto Commercial Tower Phase 1');

INSERT INTO projects (project_name, description, client_id, manager_id, start_date, expected_end_date, actual_end_date, budget, status)
SELECT 'Chakan Automated Warehouse Shed B',
       'Pre-engineered steel logistics warehouse (40,000 sq.ft.) with FM2 laser-screeded flooring and 6 hydraulic dock levellers.',
       @c_sahyadri, @admin_id, '2026-08-10', '2027-02-15', NULL, 19200000.00, 'In Progress'
WHERE NOT EXISTS (SELECT 1 FROM projects WHERE project_name = 'Chakan Automated Warehouse Shed B');

INSERT INTO projects (project_name, description, client_id, manager_id, start_date, expected_end_date, actual_end_date, budget, status)
SELECT 'Bambolim Outpatient Diagnostic Wing',
       'Turnkey civil, cleanroom interiors, HVAC, and medical gas pipeline expansion for outpatient diagnostics.',
       @c_mandovi, @admin_id, '2026-05-01', '2026-10-31', '2026-10-25', 14800000.00, 'Completed'
WHERE NOT EXISTS (SELECT 1 FROM projects WHERE project_name = 'Bambolim Outpatient Diagnostic Wing');

INSERT INTO projects (project_name, description, client_id, manager_id, start_date, expected_end_date, actual_end_date, budget, status)
SELECT 'Verna CNC Assembly Plant Structural Bay',
       'Heavy industrial assembly bay with 15-ton EOT crane girders, machine foundations, and anti-static epoxy flooring.',
       @c_deccan, @admin_id, '2026-06-01', '2026-11-15', '2026-11-12', 11500000.00, 'Completed'
WHERE NOT EXISTS (SELECT 1 FROM projects WHERE project_name = 'Verna CNC Assembly Plant Structural Bay');

INSERT INTO projects (project_name, description, client_id, manager_id, start_date, expected_end_date, actual_end_date, budget, status)
SELECT 'Candolim Boutique Resort Pool Deck & Spa',
       'Infinity-edge shotcrete swimming pool, Bali stone cladding, treated teak decking, and wellness spa pavilion.',
       @c_west, @admin_id, '2026-12-15', '2027-06-30', NULL, 16400000.00, 'Planning'
WHERE NOT EXISTS (SELECT 1 FROM projects WHERE project_name = 'Candolim Boutique Resort Pool Deck & Spa');

INSERT INTO projects (project_name, description, client_id, manager_id, start_date, expected_end_date, actual_end_date, budget, status)
SELECT 'Panaji Riverfront Office Annex',
       'Three-storey riverfront office annex requiring secant pile shoring and high-wind coastal facade glazing.',
       @c_konkan, @admin_id, '2026-09-01', '2027-04-30', NULL, 9800000.00, 'On Hold'
WHERE NOT EXISTS (SELECT 1 FROM projects WHERE project_name = 'Panaji Riverfront Office Annex');

INSERT INTO projects (project_name, description, client_id, manager_id, start_date, expected_end_date, actual_end_date, budget, status)
SELECT 'Verna Solar Carport & Utility Substation',
       'Hot-dip galvanized 60-bay solar carport canopy integrated with a 500 kVA compact electrical substation.',
       @c_deccan, @admin_id, '2027-01-10', '2027-05-20', NULL, 6500000.00, 'Created'
WHERE NOT EXISTS (SELECT 1 FROM projects WHERE project_name = 'Verna Solar Carport & Utility Substation');

INSERT INTO projects (project_name, description, client_id, manager_id, start_date, expected_end_date, actual_end_date, budget, status)
SELECT 'Chakan Cold-Storage Mezzanine Extension',
       'Steel mezzanine deck and 120mm PUF-insulated cold-room enclosure (cancelled due to client scope revision).',
       @c_sahyadri, @admin_id, '2026-08-01', '2026-12-30', NULL, 7200000.00, 'Cancelled'
WHERE NOT EXISTS (SELECT 1 FROM projects WHERE project_name = 'Chakan Cold-Storage Mezzanine Extension');

-- Lookup project IDs
SET @p1 := (SELECT project_id FROM projects WHERE project_name = 'Patto Commercial Tower Phase 1' LIMIT 1);
SET @p2 := (SELECT project_id FROM projects WHERE project_name = 'Chakan Automated Warehouse Shed B' LIMIT 1);
SET @p3 := (SELECT project_id FROM projects WHERE project_name = 'Bambolim Outpatient Diagnostic Wing' LIMIT 1);
SET @p4 := (SELECT project_id FROM projects WHERE project_name = 'Verna CNC Assembly Plant Structural Bay' LIMIT 1);
SET @p5 := (SELECT project_id FROM projects WHERE project_name = 'Candolim Boutique Resort Pool Deck & Spa' LIMIT 1);
SET @p6 := (SELECT project_id FROM projects WHERE project_name = 'Panaji Riverfront Office Annex' LIMIT 1);
SET @p7 := (SELECT project_id FROM projects WHERE project_name = 'Verna Solar Carport & Utility Substation' LIMIT 1);
SET @p8 := (SELECT project_id FROM projects WHERE project_name = 'Chakan Cold-Storage Mezzanine Extension' LIMIT 1);

-- ============================================================================
-- 3. DESIGNS (10 Engineering Drawings Covering All 6 ENUM Statuses)
--    Statuses: Draft, Submitted, Under Review, Revision Required, Approved, Rejected
-- ============================================================================

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p1, 'Tower Foundation Pile Cap Layout',
       'GFC drawing for 750mm bored cast-in-situ piles and pile cap reinforcement schedule.',
       'drawings/PCT-STR-101-v2.1.dwg', 'v2.1', 'Approved', @admin_id, @admin_id
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p1 AND design_name = 'Tower Foundation Pile Cap Layout');

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p1, 'Tower Typical Floor Framing & Slab Plan',
       'Post-tensioned slab layout and beam-column junction detailing for levels 2 through 6.',
       'drawings/PCT-STR-204-v1.4.pdf', 'v1.4', 'Under Review', @admin_id, @admin_id
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p1 AND design_name = 'Tower Typical Floor Framing & Slab Plan');

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p2, 'PEB Portal Frame & Crane Girder GA',
       'Primary tapered steel portal frames at 7.5m bay spacing with wind bracing details.',
       'drawings/CAW-PEB-102-v3.0.dwg', 'v3.0', 'Approved', @admin_id, @admin_id
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p2 AND design_name = 'PEB Portal Frame & Crane Girder GA');

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p2, 'Warehouse Dock Leveller & Flooring Detail',
       'Dock pit reinforcement and FM2 joint layout; revision requested for ramp drainage slope.',
       'drawings/CAW-CIV-115-v1.2.pdf', 'v1.2', 'Revision Required', @admin_id, @admin_id
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p2 AND design_name = 'Warehouse Dock Leveller & Flooring Detail');

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p3, 'Diagnostic Wing As-Built Architectural Plan',
       'Final as-built floor plan covering MRI/CT shielding rooms, consultation bays, and corridors.',
       'drawings/BOD-ARC-401-v4.0.pdf', 'v4.0', 'Approved', @admin_id, @admin_id
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p3 AND design_name = 'Diagnostic Wing As-Built Architectural Plan');

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p4, 'CNC Plant Steel Roof Truss & Cladding',
       'Approved structural steel roof truss fabrication drawing with ridge ventilator details.',
       'drawings/VCP-STR-108-v2.0.dwg', 'v2.0', 'Approved', @admin_id, @admin_id
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p4 AND design_name = 'CNC Plant Steel Roof Truss & Cladding');

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p5, 'Resort Pool Shell Waterproofing & MEP Plan',
       'Infinity pool balance tank hydraulics, skimmer routing, and crystalline waterproofing layers.',
       'drawings/CBR-MEP-101-v1.0.pdf', 'v1.0', 'Submitted', @admin_id, NULL
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p5 AND design_name = 'Resort Pool Shell Waterproofing & MEP Plan');

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p6, 'Riverfront Annex Retaining Wall Section',
       'Geotechnical secant pile shoring section; awaiting revised tidal water-table load factor.',
       'drawings/PRO-GEO-105-v1.1.dwg', 'v1.1', 'Revision Required', @admin_id, @admin_id
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p6 AND design_name = 'Riverfront Annex Retaining Wall Section');

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p7, 'Solar Carport Structural Footing Concept',
       'Preliminary concept layout for 60-car PV canopy columns and underground cable trenches.',
       'drawings/VSC-STR-001-v0.9.dwg', 'v0.9', 'Draft', @admin_id, NULL
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p7 AND design_name = 'Solar Carport Structural Footing Concept');

INSERT INTO designs (project_id, design_name, description, file_path, version, status, submitted_by, reviewed_by)
SELECT @p8, 'Cold-Storage Mezzanine Preliminary Framing',
       'Superseded mezzanine steel framing layout rejected after project cancellation.',
       'drawings/CCM-STR-100-v1.0.pdf', 'v1.0', 'Rejected', @admin_id, @admin_id
WHERE NOT EXISTS (SELECT 1 FROM designs WHERE project_id = @p8 AND design_name = 'Cold-Storage Mezzanine Preliminary Framing');

-- ============================================================================
-- 4. ESTIMATES (8 Estimates - One Per Sample Project) & BOQ ITEMS (27 Items)
--    Formula: total_cost = material_cost * (1 + contingency/100) * (1 + gst/100)
--    With contingency = 2.00% and gst = 18.00%, factor = 1.2036 exactly.
-- ============================================================================

INSERT INTO estimates (project_id, prepared_by, material_cost, labour_cost, equipment_cost, other_cost, total_cost, status, estimate_no, estimate_date, valid_until, description, contingency_percent, gst_percent)
SELECT @p1, @admin_id, 12000000.00, 0.00, 0.00, 0.00, 14443200.00, 'Approved',
       'EST-BS-101', '2026-06-20', '2026-08-20',
       'Core civil, structural reinforcement, masonry, and HT/LT electrical BOQ for Patto Commercial Tower.',
       2.00, 18.00
WHERE NOT EXISTS (SELECT 1 FROM estimates WHERE estimate_no = 'EST-BS-101');

INSERT INTO estimates (project_id, prepared_by, material_cost, labour_cost, equipment_cost, other_cost, total_cost, status, estimate_no, estimate_date, valid_until, description, contingency_percent, gst_percent)
SELECT @p2, @admin_id, 14000000.00, 0.00, 0.00, 0.00, 16850400.00, 'Approved',
       'EST-BS-102', '2026-07-28', '2026-09-28',
       'PEB steel frame, FM2 industrial flooring, insulated roofing, and dock levellers for Warehouse Shed B.',
       2.00, 18.00
WHERE NOT EXISTS (SELECT 1 FROM estimates WHERE estimate_no = 'EST-BS-102');

INSERT INTO estimates (project_id, prepared_by, material_cost, labour_cost, equipment_cost, other_cost, total_cost, status, estimate_no, estimate_date, valid_until, description, contingency_percent, gst_percent)
SELECT @p3, @admin_id, 10000000.00, 0.00, 0.00, 0.00, 12036000.00, 'Approved',
       'EST-BS-103', '2026-04-18', '2026-06-18',
       'Civil superstructure, anti-bacterial cleanroom finishes, and chilled-water HVAC BOQ.',
       2.00, 18.00
WHERE NOT EXISTS (SELECT 1 FROM estimates WHERE estimate_no = 'EST-BS-103');

INSERT INTO estimates (project_id, prepared_by, material_cost, labour_cost, equipment_cost, other_cost, total_cost, status, estimate_no, estimate_date, valid_until, description, contingency_percent, gst_percent)
SELECT @p4, @admin_id, 8000000.00, 0.00, 0.00, 0.00, 9628800.00, 'Approved',
       'EST-BS-104', '2026-05-15', '2026-07-15',
       'Crane runway steelwork, CNC machine foundations, and anti-static industrial epoxy flooring BOQ.',
       2.00, 18.00
WHERE NOT EXISTS (SELECT 1 FROM estimates WHERE estimate_no = 'EST-BS-104');

INSERT INTO estimates (project_id, prepared_by, material_cost, labour_cost, equipment_cost, other_cost, total_cost, status, estimate_no, estimate_date, valid_until, description, contingency_percent, gst_percent)
SELECT @p5, @admin_id, 7000000.00, 0.00, 0.00, 0.00, 8425200.00, 'Submitted',
       'EST-BS-105', '2026-11-20', '2027-01-20',
       'Shotcrete infinity pool shell, Bali stone finishes, teak decking, and UV filtration plant BOQ.',
       2.00, 18.00
WHERE NOT EXISTS (SELECT 1 FROM estimates WHERE estimate_no = 'EST-BS-105');

INSERT INTO estimates (project_id, prepared_by, material_cost, labour_cost, equipment_cost, other_cost, total_cost, status, estimate_no, estimate_date, valid_until, description, contingency_percent, gst_percent)
SELECT @p6, @admin_id, 8000000.00, 0.00, 0.00, 0.00, 9628800.00, 'Submitted',
       'EST-BS-106', '2026-08-22', '2026-10-22',
       'Secant pile retaining wall, double-glazed structural curtain wall, and interior fit-out BOQ.',
       2.00, 18.00
WHERE NOT EXISTS (SELECT 1 FROM estimates WHERE estimate_no = 'EST-BS-106');

INSERT INTO estimates (project_id, prepared_by, material_cost, labour_cost, equipment_cost, other_cost, total_cost, status, estimate_no, estimate_date, valid_until, description, contingency_percent, gst_percent)
SELECT @p7, @admin_id, 5000000.00, 0.00, 0.00, 0.00, 6018000.00, 'Draft',
       'EST-BS-107', '2026-12-02', '2027-02-02',
       'Preliminary BOQ for galvanized solar carport canopy, civil footings, and 500 kVA substation.',
       2.00, 18.00
WHERE NOT EXISTS (SELECT 1 FROM estimates WHERE estimate_no = 'EST-BS-107');

INSERT INTO estimates (project_id, prepared_by, material_cost, labour_cost, equipment_cost, other_cost, total_cost, status, estimate_no, estimate_date, valid_until, description, contingency_percent, gst_percent)
SELECT @p8, @admin_id, 6000000.00, 0.00, 0.00, 0.00, 7221600.00, 'Rejected',
       'EST-BS-108', '2026-07-25', '2026-09-25',
       'Mezzanine steelwork, 120mm PUF panels, and refrigeration utility piping (project cancelled).',
       2.00, 18.00
WHERE NOT EXISTS (SELECT 1 FROM estimates WHERE estimate_no = 'EST-BS-108');

-- Lookup estimate IDs
SET @e1 := (SELECT estimate_id FROM estimates WHERE estimate_no = 'EST-BS-101' LIMIT 1);
SET @e2 := (SELECT estimate_id FROM estimates WHERE estimate_no = 'EST-BS-102' LIMIT 1);
SET @e3 := (SELECT estimate_id FROM estimates WHERE estimate_no = 'EST-BS-103' LIMIT 1);
SET @e4 := (SELECT estimate_id FROM estimates WHERE estimate_no = 'EST-BS-104' LIMIT 1);
SET @e5 := (SELECT estimate_id FROM estimates WHERE estimate_no = 'EST-BS-105' LIMIT 1);
SET @e6 := (SELECT estimate_id FROM estimates WHERE estimate_no = 'EST-BS-106' LIMIT 1);
SET @e7 := (SELECT estimate_id FROM estimates WHERE estimate_no = 'EST-BS-107' LIMIT 1);
SET @e8 := (SELECT estimate_id FROM estimates WHERE estimate_no = 'EST-BS-108' LIMIT 1);

-- BOQ Items for EST-BS-101 (Sum = 12,000,000.00)
INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e1, 'Structural Work', 'Ready-Mix Concrete M30 Grade', 'IS 456 Pumpable RMC with fly ash', 'Cum', 450.000, 6200.00, 1
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e1 AND item_description = 'Ready-Mix Concrete M30 Grade');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e1, 'Structural Work', 'Fe550D TMT Reinforcement Steel', 'IS 1786 Corrosion-Resistant Bars', 'MT', 85.000, 68000.00, 2
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e1 AND item_description = 'Fe550D TMT Reinforcement Steel');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e1, 'Masonry & Finishing', 'AAC Block Masonry 200mm', '600x200x200mm blocks with polymer mortar', 'Sqm', 1200.000, 1150.00, 3
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e1 AND item_description = 'AAC Block Masonry 200mm');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e1, 'MEP Systems', 'HT/LT Electrical Risers & Distribution', 'Copper armoured cabling, main panels & earthing', 'LS', 1.000, 2050000.00, 4
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e1 AND item_description = 'HT/LT Electrical Risers & Distribution');

-- BOQ Items for EST-BS-102 (Sum = 14,000,000.00)
INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e2, 'PEB Steel Structure', 'Primary Portal Frames & Z-Purlins', 'IS 2062 E350 built-up tapered sections', 'MT', 92.000, 85000.00, 1
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e2 AND item_description = 'Primary Portal Frames & Z-Purlins');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e2, 'Industrial Flooring', 'Laser-Screeded FM2 Trimix Flooring', '200mm M35 concrete with hardener topping', 'Sqm', 2400.000, 950.00, 2
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e2 AND item_description = 'Laser-Screeded FM2 Trimix Flooring');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e2, 'Roofing & Cladding', 'Galvalume Insulated Roof Sheeting', '0.50mm TCT AZ150 with 50mm glasswool', 'Sqm', 2600.000, 750.00, 3
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e2 AND item_description = 'Galvalume Insulated Roof Sheeting');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e2, 'Site Works', 'Hydraulic Dock Levellers & Sectional Doors', '6-ton electro-hydraulic levellers with seals', 'Nos', 6.000, 325000.00, 4
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e2 AND item_description = 'Hydraulic Dock Levellers & Sectional Doors');

-- BOQ Items for EST-BS-103 (Sum = 10,000,000.00)
INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e3, 'Civil & Structural', 'RCC Superstructure & Lead-Lined Partitions', 'Diagnostic wing slabs, beams & X-ray shielding', 'LS', 1.000, 5200000.00, 1
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e3 AND item_description = 'RCC Superstructure & Lead-Lined Partitions');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e3, 'Cleanroom & Interiors', 'Anti-Bacterial Homogeneous Vinyl Flooring', '2mm seamless welded medical-grade vinyl', 'Sqm', 1400.000, 1800.00, 2
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e3 AND item_description = 'Anti-Bacterial Homogeneous Vinyl Flooring');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e3, 'HVAC & Medical Gas', 'Chilled Water AHU & Copper Medical Gas Piping', 'HEPA filtered AHUs with O2/vacuum manifolds', 'LS', 1.000, 2280000.00, 3
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e3 AND item_description = 'Chilled Water AHU & Copper Medical Gas Piping');

-- BOQ Items for EST-BS-104 (Sum = 8,000,000.00)
INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e4, 'Structural Steel', 'Heavy-Duty EOT Crane Runway Girders', '15-ton capacity welded plate girders & rails', 'MT', 48.000, 92000.00, 1
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e4 AND item_description = 'Heavy-Duty EOT Crane Runway Girders');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e4, 'Foundation Work', 'CNC Machine Vibration-Isolated Foundations', 'M35 reinforced pedestals with anchor bolts', 'Cum', 320.000, 6800.00, 2
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e4 AND item_description = 'CNC Machine Vibration-Isolated Foundations');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e4, 'Finishing', 'Self-Levelling Anti-Static Epoxy Coating', '3mm ESD-safe industrial floor finish', 'Sqm', 1600.000, 880.00, 3
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e4 AND item_description = 'Self-Levelling Anti-Static Epoxy Coating');

-- BOQ Items for EST-BS-105 (Sum = 7,000,000.00)
INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e5, 'Waterproofing & Shell', 'Shotcrete Pool Shell & Crystalline Coating', 'M30 guniting with integral waterproofing', 'Sqm', 420.000, 4500.00, 1
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e5 AND item_description = 'Shotcrete Pool Shell & Crystalline Coating');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e5, 'Architectural Finishes', 'Natural Bali Green Stone Cladding', '200x200mm honed natural stone with epoxy grout', 'Sqm', 550.000, 3200.00, 2
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e5 AND item_description = 'Natural Bali Green Stone Cladding');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e5, 'Decking & Pergolas', 'Weather-Treated Teakwood Pool Decking', 'SS316 concealed fasteners on GI subframe', 'Sqm', 380.000, 5500.00, 3
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e5 AND item_description = 'Weather-Treated Teakwood Pool Decking');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e5, 'Pool Filtration', 'Automated Sand Filter & UV Circulation Plant', 'Dual pumps, dosing panel & underwater LEDs', 'LS', 1.000, 1260000.00, 4
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e5 AND item_description = 'Automated Sand Filter & UV Circulation Plant');

-- BOQ Items for EST-BS-106 (Sum = 8,000,000.00)
INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e6, 'Substructure', 'Secant Pile Retaining Wall', '600mm interlocking piles with capping beam', 'Rmt', 180.000, 18500.00, 1
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e6 AND item_description = 'Secant Pile Retaining Wall');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e6, 'Facade Works', 'Double-Glazed Structural Curtain Wall', '24mm DGU low-E glass on anodized mullions', 'Sqm', 480.000, 6500.00, 2
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e6 AND item_description = 'Double-Glazed Structural Curtain Wall');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e6, 'Interior Fit-Out', 'Acoustic Ceilings & Glass Office Partitions', 'Mineral fibre tiles with 12mm toughened glass', 'LS', 1.000, 1550000.00, 3
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e6 AND item_description = 'Acoustic Ceilings & Glass Office Partitions');

-- BOQ Items for EST-BS-107 (Sum = 5,000,000.00)
INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e7, 'Steel Canopy', 'Hot-Dip Galvanized Carport Trusses', '80-micron HDG hollow sections for PV array', 'MT', 28.000, 98000.00, 1
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e7 AND item_description = 'Hot-Dip Galvanized Carport Trusses');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e7, 'Civil Foundations', 'RCC Column Footings & Cable Trenches', 'M25 concrete with precast trench covers', 'Cum', 140.000, 6400.00, 2
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e7 AND item_description = 'RCC Column Footings & Cable Trenches');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e7, 'Electrical', '500 kVA Compact Substation & Earthing Grid', '11kV/433V dry-type CSS with RMU & ACB panel', 'LS', 1.000, 1360000.00, 3
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e7 AND item_description = '500 kVA Compact Substation & Earthing Grid');

-- BOQ Items for EST-BS-108 (Sum = 6,000,000.00)
INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e8, 'Structural Steel', 'Mezzanine Decking Beams & Columns', 'ISMB 350 primary girders with profile deck', 'MT', 34.000, 86000.00, 1
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e8 AND item_description = 'Mezzanine Decking Beams & Columns');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e8, 'Insulation', '120mm PUF Insulated Cold-Room Panels', 'Cam-lock PPGI panels, 40 kg/m3 density', 'Sqm', 950.000, 2400.00, 2
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e8 AND item_description = '120mm PUF Insulated Cold-Room Panels');

INSERT INTO boq_items (estimate_id, section_name, item_description, specification, unit, quantity, rate, sort_order)
SELECT @e8, 'Refrigeration Piping', 'Pre-Insulated Utility Headers & Valves', 'Seamless steel headers with nitrile insulation', 'LS', 1.000, 796000.00, 3
WHERE NOT EXISTS (SELECT 1 FROM boq_items WHERE estimate_id = @e8 AND item_description = 'Pre-Insulated Utility Headers & Valves');

-- ============================================================================
-- 5. INVOICES (10 Invoices Across Jul-Dec 2026: Paid, Partially Paid, Unpaid)
--    Total Billed = 35,600,000.00 | Total Paid = 24,100,000.00 | Outstanding = 11,500,000.00
-- ============================================================================

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-001', @p3, @e3, @admin_id, '2026-07-10', '2026-08-09', 4200000.00, 4200000.00, 'Paid'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-001');

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-002', @p4, @e4, @admin_id, '2026-08-05', '2026-09-04', 3600000.00, 3600000.00, 'Paid'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-002');

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-003', @p1, @e1, @admin_id, '2026-08-20', '2026-09-19', 4800000.00, 4800000.00, 'Paid'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-003');

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-004', @p2, @e2, @admin_id, '2026-09-12', '2026-10-12', 5200000.00, 5200000.00, 'Paid'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-004');

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-005', @p3, @e3, @admin_id, '2026-10-18', '2026-11-17', 3800000.00, 2300000.00, 'Partially Paid'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-005');

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-006', @p1, @e1, @admin_id, '2026-10-28', '2026-11-27', 4500000.00, 2500000.00, 'Partially Paid'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-006');

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-007', @p2, @e2, @admin_id, '2026-11-10', '2026-12-10', 4000000.00, 1500000.00, 'Partially Paid'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-007');

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-008', @p6, @e6, @admin_id, '2026-10-15', '2026-11-14', 1850000.00, 0.00, 'Overdue'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-008');

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-009', @p5, @e5, @admin_id, '2026-12-01', '2026-12-31', 2400000.00, 0.00, 'Issued'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-009');

INSERT INTO invoices (invoice_number, project_id, estimate_id, created_by, invoice_date, due_date, total_amount, paid_amount, status)
SELECT 'INV-BS-2026-010', @p7, @e7, @admin_id, '2026-12-04', '2027-01-03', 1250000.00, 0.00, 'Draft'
WHERE NOT EXISTS (SELECT 1 FROM invoices WHERE invoice_number = 'INV-BS-2026-010');

-- Lookup invoice IDs
SET @inv1 := (SELECT invoice_id FROM invoices WHERE invoice_number = 'INV-BS-2026-001' LIMIT 1);
SET @inv2 := (SELECT invoice_id FROM invoices WHERE invoice_number = 'INV-BS-2026-002' LIMIT 1);
SET @inv3 := (SELECT invoice_id FROM invoices WHERE invoice_number = 'INV-BS-2026-003' LIMIT 1);
SET @inv4 := (SELECT invoice_id FROM invoices WHERE invoice_number = 'INV-BS-2026-004' LIMIT 1);
SET @inv5 := (SELECT invoice_id FROM invoices WHERE invoice_number = 'INV-BS-2026-005' LIMIT 1);
SET @inv6 := (SELECT invoice_id FROM invoices WHERE invoice_number = 'INV-BS-2026-006' LIMIT 1);
SET @inv7 := (SELECT invoice_id FROM invoices WHERE invoice_number = 'INV-BS-2026-007' LIMIT 1);

-- ============================================================================
-- 6. PAYMENTS (12 Reconciled Transactions - Exact Match With invoices.paid_amount)
-- ============================================================================

-- INV-BS-2026-001 (Total 4,200,000 = 2,500,000 + 1,700,000)
INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv1, @admin_id, '2026-07-22', 2500000.00, 'Bank Transfer', 'TXN-BS-2026-001',
       'RA Bill 1 mobilization & civil slab milestone (RTGS).'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-001');

INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv1, @admin_id, '2026-08-05', 1700000.00, 'Bank Transfer', 'TXN-BS-2026-002',
       'Balance settlement for INV-BS-2026-001 after engineer certification.'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-002');

-- INV-BS-2026-002 (Total 3,600,000 = 2,000,000 + 1,600,000)
INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv2, @admin_id, '2026-08-18', 2000000.00, 'Bank Transfer', 'TXN-BS-2026-003',
       'Steel girder supply and erection progress payment (NEFT).'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-003');

INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv2, @admin_id, '2026-09-02', 1600000.00, 'Cheque', 'TXN-BS-2026-004',
       'Final tranche cheque #482190 cleared for CNC plant foundation stage.'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-004');

-- INV-BS-2026-003 (Total 4,800,000 = 3,000,000 + 1,800,000)
INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv3, @admin_id, '2026-09-05', 3000000.00, 'Bank Transfer', 'TXN-BS-2026-005',
       'Patto Tower pile cap and basement raft concrete stage payment.'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-005');

INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv3, @admin_id, '2026-09-18', 1800000.00, 'Bank Transfer', 'TXN-BS-2026-006',
       'Full settlement for INV-BS-2026-003.'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-006');

-- INV-BS-2026-004 (Total 5,200,000 = 3,200,000 + 2,000,000)
INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv4, @admin_id, '2026-09-28', 3200000.00, 'Bank Transfer', 'TXN-BS-2026-007',
       'PEB portal frame delivery and erection milestone (RTGS).'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-007');

INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv4, @admin_id, '2026-10-10', 2000000.00, 'Cheque', 'TXN-BS-2026-008',
       'Cleared cheque #771045 for roofing & cladding completion.'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-008');

-- INV-BS-2026-005 (Total 3,800,000 | Paid 2,300,000)
INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv5, @admin_id, '2026-11-04', 2300000.00, 'Bank Transfer', 'TXN-BS-2026-009',
       'Partial payment against final handover bill (retention balance pending).'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-009');

-- INV-BS-2026-006 (Total 4,500,000 | Paid 2,500,000 = 2,000,000 + 500,000)
INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv6, @admin_id, '2026-11-14', 2000000.00, 'Bank Transfer', 'TXN-BS-2026-010',
       'Level 3 & Level 4 slab casting progress receipt.'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-010');

INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv6, @admin_id, '2026-11-25', 500000.00, 'UPI', 'TXN-BS-2026-011',
       'Interim part-payment via corporate UPI for AAC masonry batch.'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-011');

-- INV-BS-2026-007 (Total 4,000,000 | Paid 1,500,000)
INSERT INTO payments (invoice_id, recorded_by, payment_date, amount, payment_method, transaction_reference, notes)
SELECT @inv7, @admin_id, '2026-12-02', 1500000.00, 'Other', 'TXN-BS-2026-012',
       'Demand draft #DD-903214 received for FM2 flooring first bay.'
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE transaction_reference = 'TXN-BS-2026-012');

COMMIT;
