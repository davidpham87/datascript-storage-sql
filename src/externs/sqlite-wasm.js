/**
 * @fileoverview Externs for @sqlite.org/sqlite-wasm OO1 API
 * @externs
 */

var sqlite3InitModule = function() {};

/** @constructor */
function SQLiteOO1DB(filename, flags) {}

SQLiteOO1DB.prototype.exec = function(sql, opts) {};
SQLiteOO1DB.prototype.prepare = function(sql) {};
SQLiteOO1DB.prototype.close = function() {};

/** @constructor */
function SQLiteOO1Statement() {}

SQLiteOO1Statement.prototype.bind = function(params) {};
SQLiteOO1Statement.prototype.step = function() {};
SQLiteOO1Statement.prototype.get = function(colNames) {};
SQLiteOO1Statement.prototype.finalize = function() {};

/** @constructor */
function SQLiteOO1() {}

SQLiteOO1.prototype.DB = SQLiteOO1DB;

/** @constructor */
function SQLiteWasmModule() {}

SQLiteWasmModule.prototype.oo1 = SQLiteOO1;
SQLiteWasmModule.prototype.version = {};
