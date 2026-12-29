use crate::{
    health::{heart_rate, sleep},
    personalization::ranking,
};
use jni::objects::{JIntArray, JLongArray, JObject};
use jni::sys::{jintArray, jlongArray};
use jni::JNIEnv;
use std::ptr;

#[no_mangle]
pub extern "system" fn Java_com_kakao_taxi_RustCore_heartRate(
    env: JNIEnv,
    _this: JObject,
    input: JLongArray,
) -> jintArray {
    let result = (|| {
        let len = env.get_array_length(&input).ok()?;
        let mut samples = vec![0; len as usize];
        env.get_long_array_region(&input, 0, &mut samples).ok()?;
        let stats = heart_rate::summarize(&samples)?;
        let output = env.new_int_array(stats.len() as i32).ok()?;
        env.set_int_array_region(&output, 0, &stats).ok()?;
        Some(output.into_raw())
    })();
    result.unwrap_or(ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_kakao_taxi_RustCore_sleepTotals(
    env: JNIEnv,
    _this: JObject,
    input: JLongArray,
) -> jlongArray {
    let result = (|| {
        let len = env.get_array_length(&input).ok()?;
        let mut pairs = vec![0; len as usize];
        env.get_long_array_region(&input, 0, &mut pairs).ok()?;
        let totals = sleep::totals(&pairs)?;
        let output = env.new_long_array(totals.len() as i32).ok()?;
        env.set_long_array_region(&output, 0, &totals).ok()?;
        Some(output.into_raw())
    })();
    result.unwrap_or(ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_kakao_taxi_RustCore_cardOrder(
    env: JNIEnv,
    _this: JObject,
    input: JIntArray,
) -> jintArray {
    let result = (|| {
        let len = env.get_array_length(&input).ok()?;
        let mut priorities = vec![0; len as usize];
        env.get_int_array_region(&input, 0, &mut priorities).ok()?;
        let indices = ranking::order(&priorities);
        let output = env.new_int_array(len).ok()?;
        env.set_int_array_region(&output, 0, &indices).ok()?;
        Some(output.into_raw())
    })();
    result.unwrap_or(ptr::null_mut())
}
