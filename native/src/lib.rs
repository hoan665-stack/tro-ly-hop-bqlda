//! JNI cầu nối TinyASR cho app Trợ lý họp Ban QLDA (lớp Kotlin vn.banqlda.trolyhop.asr.TinyAsr).
//! Mọi hàm gọi trên MỘT luồng (luồng ASR của app). Con trỏ đối tượng trả về dưới dạng Long.
#![allow(unsafe_code, non_snake_case)]

use jni::JNIEnv;
use jni::objects::{JClass, JFloatArray, JString};
use jni::sys::{jfloat, jint, jlong, jstring};
use std::ffi::{CStr, CString, c_char, c_void};
use std::ptr::null_mut;

pub use tinyasr;

unsafe extern "C" {
    fn tinyasr_load_file(asr: *const c_char, vad: *const c_char, err: *mut c_char, err_len: usize) -> *mut c_void;
    fn tinyasr_free(m: *mut c_void);
    fn tinyasr_set_threads(m: *mut c_void, threads: u32);
    fn tinyasr_session_new(m: *const c_void, lang: *const c_char, clock: Option<extern "C" fn() -> f64>, beam: u32,
                           low_cpu: i32, err: *mut c_char, err_len: usize) -> *mut c_void;
    fn tinyasr_session_push(s: *mut c_void, pcm: *const f32, n: usize) -> *const c_char;
    fn tinyasr_session_finish(s: *mut c_void) -> *const c_char;
    fn tinyasr_session_set_context(s: *mut c_void, title: *const c_char, desc: *const c_char, caption: *const c_char, score: f32);
    fn tinyasr_session_free(s: *mut c_void);
    fn tinyasr_file_new(m: *const c_void, lang: *const c_char, beam: u32, err: *mut c_char, err_len: usize) -> *mut c_void;
    fn tinyasr_file_set_context(f: *mut c_void, title: *const c_char, desc: *const c_char, caption: *const c_char, score: f32);
    fn tinyasr_file_push(f: *mut c_void, pcm: *const f32, n: usize);
    fn tinyasr_file_finish(f: *mut c_void);
    fn tinyasr_file_next(f: *mut c_void) -> *const c_char;
    fn tinyasr_file_progress(f: *const c_void) -> f32;
    fn tinyasr_file_free(f: *mut c_void);
}

fn jstr(env: &mut JNIEnv, s: &JString) -> CString {
    let v: String = if s.is_null() { String::new() } else { env.get_string(s).map(|x| x.into()).unwrap_or_default() };
    CString::new(v.replace('\0', " ")).unwrap_or_default()
}

fn out(env: &mut JNIEnv, p: *const c_char) -> jstring {
    if p.is_null() {
        return null_mut();
    }
    // SAFETY: tinyasr trả chuỗi UTF-8 kết thúc NUL, còn hiệu lực tới lần gọi sau.
    let s = unsafe { CStr::from_ptr(p) }.to_string_lossy();
    env.new_string(s.as_ref()).map(|j| j.into_raw()).unwrap_or(null_mut())
}

fn throw(env: &mut JNIEnv, err: &[u8]) {
    let msg = String::from_utf8_lossy(&err[..err.iter().position(|&b| b == 0).unwrap_or(err.len())]).to_string();
    let _ = env.throw_new("java/lang/IllegalStateException", if msg.is_empty() { "tinyasr: lỗi không rõ".into() } else { msg });
}

fn floats(env: &mut JNIEnv, a: &JFloatArray, n: jint) -> Vec<f32> {
    let mut buf = vec![0f32; n.max(0) as usize];
    if n > 0 {
        let _ = env.get_float_array_region(a, 0, &mut buf);
    }
    buf
}

extern "C" fn clock() -> f64 {
    let mut ts = libc::timespec { tv_sec: 0, tv_nsec: 0 };
    // SAFETY: con trỏ hợp lệ tới timespec.
    unsafe { libc::clock_gettime(libc::CLOCK_MONOTONIC, &mut ts) };
    ts.tv_sec as f64 + ts.tv_nsec as f64 * 1e-9
}

/// Ghim luồng gọi vào các nhân lớn (cpu_capacity >= 90% lớn nhất). Trả số nhân lớn, 0 nếu không rõ.
#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_pinBigCores(_env: JNIEnv, _c: JClass) -> jint {
    let mut caps = Vec::new();
    for i in 0..1024 {
        match std::fs::read_to_string(format!("/sys/devices/system/cpu/cpu{i}/cpu_capacity")) {
            Ok(s) => caps.push(s.trim().parse::<i32>().unwrap_or(0)),
            Err(_) => break,
        }
    }
    let max = caps.iter().copied().max().unwrap_or(0);
    if max <= 0 {
        return 0;
    }
    // SAFETY: cpu_set_t khởi tạo bằng 0 rồi đặt bit, truyền đúng kích thước.
    unsafe {
        let mut set: libc::cpu_set_t = std::mem::zeroed();
        let mut big = 0;
        for (i, &c) in caps.iter().enumerate() {
            if c * 10 >= max * 9 {
                libc::CPU_SET(i, &mut set);
                big += 1;
            }
        }
        if big > 0 {
            libc::sched_setaffinity(0, std::mem::size_of::<libc::cpu_set_t>(), &set);
        }
        big
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_load(mut env: JNIEnv, _c: JClass, asr: JString, vad: JString, threads: jint) -> jlong {
    let (a, v) = (jstr(&mut env, &asr), jstr(&mut env, &vad));
    let mut err = [0u8; 512];
    // SAFETY: đường dẫn kết thúc NUL; err đủ chỗ.
    let m = unsafe { tinyasr_load_file(a.as_ptr(), v.as_ptr(), err.as_mut_ptr() as *mut c_char, err.len()) };
    if m.is_null() {
        throw(&mut env, &err);
        return 0;
    }
    unsafe { tinyasr_set_threads(m, threads.max(1) as u32) };
    m as jlong
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_free(_env: JNIEnv, _c: JClass, m: jlong) {
    unsafe { tinyasr_free(m as *mut c_void) }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_sessionNew(mut env: JNIEnv, _c: JClass, m: jlong, lang: JString, beam: jint) -> jlong {
    let l = jstr(&mut env, &lang);
    let mut err = [0u8; 512];
    let s = unsafe { tinyasr_session_new(m as *const c_void, l.as_ptr(), Some(clock), beam.max(0) as u32, 0, err.as_mut_ptr() as *mut c_char, err.len()) };
    if s.is_null() {
        throw(&mut env, &err);
        return 0;
    }
    s as jlong
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_sessionContext(mut env: JNIEnv, _c: JClass, s: jlong, title: JString, desc: JString) {
    let (t, d) = (jstr(&mut env, &title), jstr(&mut env, &desc));
    unsafe { tinyasr_session_set_context(s as *mut c_void, t.as_ptr(), d.as_ptr(), std::ptr::null(), 0.0) }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_sessionPush(mut env: JNIEnv, _c: JClass, s: jlong, pcm: JFloatArray, n: jint) -> jstring {
    let buf = floats(&mut env, &pcm, n);
    let p = unsafe { tinyasr_session_push(s as *mut c_void, buf.as_ptr(), buf.len()) };
    out(&mut env, p)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_sessionFinish(mut env: JNIEnv, _c: JClass, s: jlong) -> jstring {
    let p = unsafe { tinyasr_session_finish(s as *mut c_void) };
    out(&mut env, p)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_sessionFree(_env: JNIEnv, _c: JClass, s: jlong) {
    unsafe { tinyasr_session_free(s as *mut c_void) }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_fileNew(mut env: JNIEnv, _c: JClass, m: jlong, lang: JString, beam: jint) -> jlong {
    let l = jstr(&mut env, &lang);
    let mut err = [0u8; 512];
    let f = unsafe { tinyasr_file_new(m as *const c_void, l.as_ptr(), beam.max(0) as u32, err.as_mut_ptr() as *mut c_char, err.len()) };
    if f.is_null() {
        throw(&mut env, &err);
        return 0;
    }
    f as jlong
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_fileContext(mut env: JNIEnv, _c: JClass, f: jlong, title: JString, desc: JString) {
    let (t, d) = (jstr(&mut env, &title), jstr(&mut env, &desc));
    unsafe { tinyasr_file_set_context(f as *mut c_void, t.as_ptr(), d.as_ptr(), std::ptr::null(), 0.0) }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_filePush(mut env: JNIEnv, _c: JClass, f: jlong, pcm: JFloatArray, n: jint) {
    let buf = floats(&mut env, &pcm, n);
    unsafe { tinyasr_file_push(f as *mut c_void, buf.as_ptr(), buf.len()) }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_fileFinish(_env: JNIEnv, _c: JClass, f: jlong) {
    unsafe { tinyasr_file_finish(f as *mut c_void) }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_fileNext(mut env: JNIEnv, _c: JClass, f: jlong) -> jstring {
    let p = unsafe { tinyasr_file_next(f as *mut c_void) };
    out(&mut env, p)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_fileProgress(_env: JNIEnv, _c: JClass, f: jlong) -> jfloat {
    unsafe { tinyasr_file_progress(f as *const c_void) }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_vn_banqlda_trolyhop_asr_TinyAsr_fileFree(_env: JNIEnv, _c: JClass, f: jlong) {
    unsafe { tinyasr_file_free(f as *mut c_void) }
}
